package com.sentinelx.operations;

import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import static com.sentinelx.common.Access.*;

@RestController
@RequestMapping("/api/v1")
@Transactional
class Investigations {
 private final Operations ops;
 Investigations(Operations ops){this.ops=ops;}
 record Objective(@NotBlank @Size(max=512) String objective){}
 @PostMapping("/incidents/{id}/investigations")
 Map<String,UUID> start(@RequestHeader("X-Organization-Id") UUID org,@PathVariable UUID id,
 @RequestHeader(value="Idempotency-Key",required=false) UUID key,@Valid @RequestBody Objective request){
    UUID project=(UUID)ops.incident(org,id,"INCIDENT_WRITE").get("project_id");
    UUID job=ops.acl.create(org,key,"INVESTIGATION_REQUESTED",List.of(id,request),jid->{
      ops.db.update("insert into investigations(id,organization_id,project_id,incident_id,actor_id,objective) values(?,?,?,?,?,?)",
       jid,org,project,id,ops.acl.actor(),request.objective());
      ops.enqueue(org,project,jid,false);
    });
    return Map.of("id",job);
 }
 @GetMapping("/investigations")
 List<Map<String,Object>> list(@RequestHeader("X-Organization-Id") UUID org,@RequestParam UUID projectId){
   ops.acl.project(org,projectId,null);
   return ops.db.queryForList("select id,incident_id,status,objective,created_at from investigations where organization_id=? and project_id=? order by created_at desc limit 100",org,projectId);
 }
 @GetMapping("/investigations/{id}")
 Map<String,Object> read(@RequestHeader("X-Organization-Id") UUID org,@PathVariable UUID id){
   ops.acl.require(org,null);
   var job=ops.acl.one("select * from investigations where organization_id=? and id=?",org,id);
   ops.acl.project(org,(UUID)job.get("project_id"),null);
   Object report=job.remove("report");
   if(report!=null)job.put("report",ops.parse(report));
   return job;
 }
 @GetMapping("/investigations/{id}/steps")
 List<Map<String,Object>> steps(@RequestHeader("X-Organization-Id") UUID org,@PathVariable UUID id){
   read(org,id);
   return ops.db.queryForList("select step,created_at,details::text from investigation_steps where investigation_id=? order by created_at",id);
 }
 @GetMapping("/investigations/{id}/report")
 Object report(@RequestHeader("X-Organization-Id") UUID org,@PathVariable UUID id){
    Object report=read(org,id).get("report");if(report==null)throw conflict();return report;
 }
 @PostMapping("/investigations/{id}/cancel")
 Map<String,Object> cancel(@RequestHeader("X-Organization-Id") UUID org,@PathVariable UUID id){
    var job=read(org,id);
    ops.acl.project(org,(UUID)job.get("project_id"),"INCIDENT_WRITE");
    if(ops.db.update("update investigations set status='CANCELLED',finished_at=now() where id=? and status in ('QUEUED','RUNNING')",id)!=1)throw conflict();
    ops.acl.audit().log(org,ops.acl.actor(),"INVESTIGATION_CANCELLED",id);
    return read(org,id);
 }
}
