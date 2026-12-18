package com.sentinelx.operations;

import com.fasterxml.jackson.databind.JsonNode;
import static com.sentinelx.common.Access.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

@RestController
@Transactional
@RequestMapping("/internal/cortex/{job}")
class CortexBridge {
 private final Operations ops;
 private final byte[] secret;
 CortexBridge(Operations ops,@Value("${SERVICE_TOKEN}") String secret){
   this.ops=ops;this.secret=secret.getBytes(StandardCharsets.UTF_8);
 }
 private Map<String,Object> check(UUID job,String supplied){
   if(!MessageDigest.isEqual(secret,supplied.getBytes(StandardCharsets.UTF_8))) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
   var row=ops.acl.one("select * from investigations where id=? for update",job);
   if(!Set.of("QUEUED","RUNNING").contains(row.get("status")))throw new ResponseStatusException(HttpStatus.GONE);
   if(!ops.allowed((UUID)row.get("organization_id"),(UUID)row.get("project_id"),(UUID)row.get("actor_id"),"INCIDENT_WRITE")){
     ops.db.update("update investigations set status='CANCELLED',finished_at=now() where id=?",job);
     throw new ResponseStatusException(HttpStatus.GONE);
   }
   return row;
 }
 @PostMapping("/tool/{tool}")
 @Transactional(noRollbackFor=ResponseStatusException.class)
 Object tool(@RequestHeader("X-Service-Token") String token,@PathVariable UUID job,@PathVariable String tool,
             @RequestBody JsonNode args){
   var row=check(job,token);
   UUID org=(UUID)row.get("organization_id"),project=(UUID)row.get("project_id"),id=(UUID)row.get("incident_id");
   ops.db.update("update investigations set status='RUNNING' where id=?",job);
   Object output=switch(tool){
    case "get_incident"->Map.of("incident",ops.acl.one("select id,title,severity,status,created_at from incidents where id=?",id),
        "objective",row.get("objective"),"local_summary",ops.policy(org).get("local_summary"));
    case "retrieve_evidence"->ops.db.queryForList("""
        select e.id,e.evidence_type,e.source_ref,e.created_at,r.report::text as report,s.source,s.detail,
        t.kind,t.indicator,t.confidence,t.expires_at
        from incident_evidence e left join monitoring_windows w on w.incident_id=e.incident_id
        left join monitoring_results r on w.id=r.window_id and e.source_ref='monitoring/'||w.id||'/'||r.revision
        left join security_events s on s.incident_id=e.incident_id and e.source_ref='events/'||s.id
        left join threat_indicators t on t.id=s.indicator_id
        where e.incident_id=? order by e.created_at limit 20
        """,id);
    case "get_related_incidents"->ops.db.queryForList("select id,title,status,created_at from incidents where project_id=? and id<>? order by created_at desc limit 5",project,id);
    case "knowledge"->{
      JsonNode vector=args.path("vector");
      if(!vector.isArray()||vector.size()!=256)throw invalid();
      for(var n:vector)if(!n.isNumber()||!Double.isFinite(n.asDouble()))throw invalid();
      yield ops.db.queryForList("""
       select id,title,left(content,1500) as content from documents
       where project_id=? and organization_id=? and private=false and embedding is not null
        and (embedding <=> ?::vector)<0.995 order by embedding <=> ?::vector limit 4
       """,project,org,vector.toString(),vector.toString());
    }
    default->throw invalid();
   };
   var ids=new ArrayList<Object>();
   if(output instanceof List<?> list)for(var item:list)ids.add(((Map<?,?>)item).get("id"));
   ops.db.update("insert into investigation_steps(investigation_id,step,details) values(?,?,?::jsonb) on conflict do nothing",job,tool,ops.acl.json(Map.of("references",ids)));
   return output;
 }

 @PostMapping("/finish")
 @Transactional(noRollbackFor=ResponseStatusException.class)
 @ResponseStatus(HttpStatus.NO_CONTENT)
 void finish(@RequestHeader("X-Service-Token") String token,@PathVariable UUID job,@RequestBody JsonNode report){
   var row=check(job,token);
   UUID id=(UUID)row.get("incident_id"),org=(UUID)row.get("organization_id");
   if(!job.toString().equals(report.path("investigation_id").asText())||!id.toString().equals(report.path("incident_id").asText())
      ||!report.path("findings").isArray()||report.toString().length()>100000)throw invalid();
   Set<String> evidence=new HashSet<>(ops.db.queryForList("select id::text from incident_evidence where incident_id=?",String.class,id));
   var citations=new ArrayList<JsonNode>();
   for(var finding:report.path("findings"))citations.add(finding.path("evidence_ids"));
   for(var hypothesis:report.path("hypotheses"))citations.add(hypothesis.path("supporting_evidence_ids"));
   for(var refs:citations){
     if(!refs.isArray()||refs.isEmpty())throw invalid();
     for(var ref:refs)if(!evidence.contains(ref.asText()))throw invalid();
   }
   ops.db.update("update investigations set report=?::jsonb,status='COMPLETED',finished_at=now() where id=?",report.toString(),job);
   ops.acl.audit().log(org,null,"INVESTIGATION_COMPLETED",job);
   ops.enqueue(org,(UUID)row.get("project_id"),job,true);
 }
}
