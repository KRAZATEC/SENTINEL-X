package com.sentinelx.telemetry;

import com.fasterxml.jackson.databind.JsonNode;

import static com.sentinelx.common.Access.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
class Ingestion {
 private final Windows store;
 Ingestion(Windows store){this.store=store;}
 private static final Set<String> FIELDS=Set.of("event_id","event_timestamp","request_id","features","latency_ms","status","prediction","ground_truth","label_source");

 static String hash(String input){
   try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8)));}
   catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
 }
 static void require(boolean ok){if(!ok)throw invalid();}
 static boolean number(JsonNode v){return v.isNumber()&&Math.abs(v.asDouble())<=1e30;}
 static boolean scalar(JsonNode v){return number(v)||v.isBoolean()||(v.isTextual()&&v.asText().length()<=256);}
 static void features(JsonNode schema,JsonNode data){
   require(data.isObject()&&data.size()==schema.size()&&data.size()<=128);
   schema.fields().forEachRemaining(entry->{
     JsonNode v=data.path(entry.getKey());
     require(v.isNull()||switch(entry.getValue().asText()){
       case "NUMBER"->number(v);
       case "STRING"->v.isTextual()&&v.asText().length()<=256;
       case "BOOLEAN"->v.isBoolean();
       default->false;
     });
   });
 }

 UUID baseline(UUID org,UUID version,String task,JsonNode samples,UUID key){
   var v=store.version(org,version,"MODEL_WRITE");
   require(Set.of("classification","regression").contains(task)&&samples.isArray()&&samples.size()>=30&&samples.size()<=1000);
   var schema=store.parse(v.get("input_schema"));
   samples.forEach(s->features(schema,s));
   String data=store.acl.json(samples);
   require(data.length()<=750000);
   return store.acl.create(org,key,"BASELINE_CREATED",List.of(version,task,samples),id->
     store.db.update("insert into model_baselines(id,version_id,task,samples) values(?,?,?,?::jsonb)",id,version,task,data));
 }

 Map<String,Object> issue(UUID org,UUID version){
   store.version(org,version,"ADMIN");
   byte[] secret=new byte[32];new SecureRandom().nextBytes(secret);
   String raw="sx_"+HexFormat.of().formatHex(secret);
   UUID id=UUID.randomUUID();
   store.db.update("insert into project_api_keys(id,version_id,digest) values(?,?,?)",id,version,hash(raw));
   store.acl.audit().log(org,store.acl.actor(),"INGEST_KEY_CREATED",id);
   return Map.of("id",id,"api_key",raw);
 }
 void revoke(UUID org,UUID version,UUID key){
   store.version(org,version,"ADMIN");
   if(store.db.update("update project_api_keys set revoked_at=now() where id=? and version_id=? and revoked_at is null",key,version)!=1) throw missing();
   store.acl.audit().log(org,store.acl.actor(),"INGEST_KEY_REVOKED",key);
 }

 private UUID validate(JsonNode schema,JsonNode row,boolean regression){
   require(row.isObject());row.fieldNames().forEachRemaining(k->require(FIELDS.contains(k)));
   features(schema,row.path("features"));
   require(row.path("request_id").isTextual()&&!row.path("request_id").asText().isBlank()&&row.path("request_id").asText().length()<=128);
   require(Set.of("SUCCESS","ERROR").contains(row.path("status").asText()));
   JsonNode ms=row.path("latency_ms");
   require(number(ms)&&ms.asDouble()>=0&&ms.asDouble()<=86400000);
   JsonNode p=row.path("prediction"),value=p.path("value"),truth=row.path("ground_truth");
   require(p.isObject()&&scalar(value)&&(!regression||number(value)));
   p.fieldNames().forEachRemaining(k->require(Set.of("value","probabilities","confidence").contains(k)));
   require(truth.isMissingNode()||truth.isNull()||(regression?number(truth):scalar(truth)));
   if(row.has("label_source")) require(row.get("label_source").isTextual()&&row.get("label_source").asText().length()<=128);
   if(p.has("confidence")){var c=p.get("confidence");require(number(c)&&c.asDouble()>=0&&c.asDouble()<=1);}
   if(p.has("probabilities")){
     var probabilities=p.get("probabilities");require(probabilities.isObject()&&probabilities.size()<=100);
     double sum=0;
     for(var prob:probabilities){require(number(prob)&&prob.asDouble()>=0&&prob.asDouble()<=1);sum+=prob.asDouble();}
     require(Math.abs(sum-1)<1e-6);
   }
   try{
     OffsetDateTime.parse(row.path("event_timestamp").asText());
     return UUID.fromString(row.path("event_id").asText());
   }catch(DateTimeException|IllegalArgumentException e){throw invalid();}
 }

 Map<String,Object> accept(String token,UUID batch,JsonNode events){
   var rows=store.db.queryForList("select version_id from project_api_keys where digest=? and revoked_at is null for share",hash(token));
   if(rows.isEmpty()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
   var version=(UUID)rows.getFirst().get("version_id");
   require(events.isArray()&&events.size()>0&&events.size()<=512);
   String serialized=store.acl.json(events);
   require(serialized.length()<=750000);
   String digest=hash(serialized);
   var baseline=store.acl.one("""
    select b.id,b.task,v.input_schema from model_baselines b join model_versions v on b.version_id=v.id
    where b.version_id=? order by b.created_at desc limit 1
    """,version);
   UUID window=UUID.randomUUID();
   if(store.db.update("""
       insert into monitoring_windows(id,version_id,baseline_id,batch_id,correlation_id,input_digest)
       values(?,?,?,?,?,?) on conflict(version_id,batch_id) do nothing
       """,window,version,baseline.get("id"),batch,UUID.fromString(MDC.get("correlationId")),digest)==0){
      var previous=store.acl.one("select id,input_digest from monitoring_windows where version_id=? and batch_id=?",version,batch);
      if(!digest.equals(previous.get("input_digest")))throw conflict();
      return Map.of("window_id",previous.get("id"),"duplicate",true);
   }
   var schema=store.parse(baseline.get("input_schema"));
   var inserts=new ArrayList<Object[]>();
   for(JsonNode row:events){
     UUID event=validate(schema,row,"regression".equals(baseline.get("task")));
     inserts.add(new Object[]{version,event,window,inserts.size(),store.acl.json(row)});
   }
   store.db.batchUpdate("insert into prediction_events values(?,?,?,?,?::jsonb)",inserts);
   store.submit(window);
   return Map.of("window_id",window,"duplicate",false);
 }

 void label(UUID org,UUID version,UUID event,JsonNode truth,String source){
   store.version(org,version,"MODEL_WRITE");
   var window=store.acl.one("""
     select w.id,w.result,b.task from prediction_events e join monitoring_windows w on e.window_id=w.id
     join model_baselines b on w.baseline_id=b.id where e.version_id=? and e.event_id=? for update of w
     """,version,event);
   require(truth!=null&&("regression".equals(window.get("task"))?number(truth):scalar(truth))&&source!=null&&!source.isBlank()&&source.length()<=128);
   if(window.get("result")==null)throw conflict();
   UUID id=(UUID)window.get("id");
   store.db.update("update prediction_events set payload=payload||?::jsonb where version_id=? and event_id=?",
       store.acl.json(Map.of("ground_truth",truth,"label_source",source)),version,event);
   store.db.update("update monitoring_windows set result=null,revision=revision+1 where id=?",id);
   store.acl.audit().log(org,store.acl.actor(),"LABEL_UPDATED",event);
   store.submit(id);
 }
}
