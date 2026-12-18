package com.sentinelx.operations;

import java.time.*;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import static com.sentinelx.common.Access.*;

@RestController
@RequestMapping("/api/v1")
@Transactional
class Intelligence {
 private final Operations ops;
 private final RestClient ai;
 Intelligence(Operations ops,@Value("${SERVICE_TOKEN}") String secret){
   this.ops=ops;
   var factory=new SimpleClientHttpRequestFactory();factory.setConnectTimeout(3000);factory.setReadTimeout(12000);
   ai=RestClient.builder().requestFactory(factory).baseUrl("http://ai:8000/v1")
      .defaultHeader("Authorization","Bearer "+secret).build();
 }
 record Document(@NotBlank @Size(max=100) String title,@NotBlank @Size(max=4000) String content,boolean personal){}
 record Indicator(@NotBlank @Pattern(regexp="IP|DOMAIN|URL|HASH") String kind,@NotBlank @Size(max=512) String indicator,
    @NotBlank @Size(max=100) String source,@Min(0) @Max(100) int confidence,@NotNull OffsetDateTime expiresAt,
    @Pattern(regexp="T[0-9]{4}([.][0-9]{3})?") String technique){}
 record Signal(@NotBlank @Size(max=100) String source,@NotBlank @Size(max=1000) String detail,
    @NotBlank @Pattern(regexp="IP|DOMAIN|URL|HASH") String kind,@NotBlank @Size(max=512) String indicator){}
 @GetMapping("/ai/providers")
 Object providers(@RequestHeader("X-Organization-Id") UUID org){
    ops.acl.require(org,"ADMIN");return ai.get().uri("/providers").retrieve().body(Object.class);
 }
 @PostMapping("/ai/providers/health-check")
 Object health(@RequestHeader("X-Organization-Id") UUID org){
    ops.acl.require(org,"ADMIN");return ai.post().uri("/providers/health-check").retrieve().body(Object.class);
 }
 @PostMapping("/documents")
 Map<String,UUID> document(@RequestHeader("X-Organization-Id") UUID org,@RequestParam UUID projectId,@Valid @RequestBody Document document){
    ops.acl.project(org,projectId,"ADMIN");
    var vector=ai.post().uri("/embeddings").body(Map.of("text",document.title()+" "+document.content())).retrieve().body(double[].class);
    UUID id=UUID.randomUUID();
    ops.db.update("insert into documents(id,organization_id,project_id,author_id,title,content,private,embedding) values(?,?,?,?,?,?,?,?::vector)",
       id,org,projectId,ops.acl.actor(),document.title(),document.content(),document.personal(),ops.acl.json(vector));
    ops.acl.audit().log(org,ops.acl.actor(),"DOCUMENT_ADDED",id);
    return Map.of("id",id);
 }
 @GetMapping("/documents")
 List<Map<String,Object>> documents(@RequestHeader("X-Organization-Id") UUID org,@RequestParam UUID projectId){
    ops.acl.project(org,projectId,null);
    return ops.db.queryForList("select id,title,content,private,created_at from documents where project_id=? and (private=false or author_id=?) order by created_at desc limit 100",projectId,ops.acl.actor());
 }
 @GetMapping("/indicators")
 List<Map<String,Object>> indicators(@RequestHeader("X-Organization-Id") UUID org,@RequestParam UUID projectId){
    ops.acl.project(org,projectId,null);
    return ops.db.queryForList("select *,expires_at<=now() as stale from threat_indicators where project_id=? order by retrieved_at desc limit 100",projectId);
 }
 @PostMapping("/indicators")
 Map<String,Object> indicator(@RequestHeader("X-Organization-Id") UUID org,@RequestParam UUID projectId,@Valid @RequestBody Indicator input){
    ops.acl.project(org,projectId,"INCIDENT_WRITE");
    var row=ops.acl.one("""
      insert into threat_indicators(id,organization_id,project_id,kind,indicator,source,confidence,expires_at,technique)
      values(?,?,?,?,?,?,?,?,?) on conflict(project_id,kind,indicator) do update set retrieved_at=now(),
      expires_at=excluded.expires_at,source=excluded.source,confidence=excluded.confidence,technique=excluded.technique returning *
      """,UUID.randomUUID(),org,projectId,input.kind(),input.indicator().strip(),input.source(),input.confidence(),input.expiresAt(),input.technique());
    ops.acl.audit().log(org,ops.acl.actor(),"INDICATOR_SYNCED",(UUID)row.get("id"));return row;
 }
 @PostMapping("/telemetry/events")
 Map<String,Object> event(@RequestHeader("X-Organization-Id") UUID org,@RequestParam UUID projectId,
      @RequestHeader("Idempotency-Key") UUID key,@Valid @RequestBody Signal signal){
    ops.acl.project(org,projectId,"INCIDENT_WRITE");
    UUID id=ops.acl.create(org,key,"EVENT_RECEIVED",List.of(projectId,signal),event->{
      var matches=ops.db.queryForList("""
        select id from threat_indicators where project_id=? and kind=? and indicator=? and expires_at>now() and confidence>=70
        """,UUID.class,projectId,signal.kind(),signal.indicator().strip());
      UUID incident=matches.isEmpty()?null:UUID.randomUUID();
      if(incident!=null){
        ops.db.update("insert into incidents(id,organization_id,project_id,title,severity) values(?,?,?,?,'HIGH')",incident,org,projectId,"Indicator match · "+signal.source());
        ops.db.update("insert into incident_evidence(id,organization_id,project_id,incident_id,source_ref,evidence_type) values(?,?,?,?,?,'INDICATOR_MATCH')",UUID.randomUUID(),org,projectId,incident,"events/"+event);
        ops.acl.audit().log(org,ops.acl.actor(),"INDICATOR_INCIDENT",incident);
      }
      ops.db.update("insert into security_events(id,organization_id,project_id,source,detail,indicator_id,incident_id) values(?,?,?,?,?,?,?)",
       event,org,projectId,signal.source(),signal.detail(),matches.isEmpty()?null:matches.getFirst(),incident);
    });
    return ops.acl.one("select * from security_events where id=? and project_id=?",id,projectId);
 }
 @GetMapping("/telemetry/events")
 List<Map<String,Object>> events(@RequestHeader("X-Organization-Id") UUID org,@RequestParam UUID projectId){
   ops.acl.project(org,projectId,null);
   return ops.db.queryForList("select * from security_events where project_id=? order by observed_at desc limit 100",projectId);
 }
 @GetMapping("/detections")
 List<Map<String,Object>> detections(@RequestHeader("X-Organization-Id") UUID org,@RequestParam UUID projectId){
   ops.acl.project(org,projectId,null);
   return ops.db.queryForList("""
     select w.id,w.version_id,w.created_at,w.incident_id,w.revision,w.result->>'state' as state,
        w.result->'anomalies'->>'count' as flags
     from monitoring_windows w join model_versions v on v.id=w.version_id
     where v.project_id=? and w.result is not null order by w.created_at desc limit 100
     """,projectId);
 }
 @GetMapping({"/detections/{id}","/detections/{id}/explanation"})
 Object explanation(@RequestHeader("X-Organization-Id") UUID org,@PathVariable UUID id){
   ops.acl.require(org,null);
   var r=ops.acl.one("select v.project_id,w.result from monitoring_windows w join model_versions v on w.version_id=v.id where w.id=? and v.organization_id=? and w.result is not null",id,org);
   ops.acl.project(org,(UUID)r.get("project_id"),null);return ops.parse(r.get("result"));
 }
}
