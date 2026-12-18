package com.sentinelx.operations;

import static com.sentinelx.common.Access.*;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;

@RestController
@RequestMapping("/api/v1")
@Transactional
class ResponseController {
 enum Type { INTERNAL_TICKET, MARK_FOR_REVIEW, DIAGNOSTIC, MODEL_ROLLBACK_SIMULATION }
 record Proposal(@NotNull UUID incidentId,@NotNull Type actionType,@NotBlank @Size(max=400) String reason){}
 record Policy(@NotNull Boolean responsesEnabled,@NotNull Boolean localSummary){}
 private final Operations ops;
 ResponseController(Operations ops){this.ops=ops;}

 @GetMapping("/ai/policy")
 Map<String,Object> policy(@RequestHeader("X-Organization-Id") UUID org){
   ops.acl.require(org,null);return ops.policy(org);
 }
 @PutMapping("/ai/policy")
 Map<String,Object> update(@RequestHeader("X-Organization-Id") UUID org,@Valid @RequestBody Policy policy){
   ops.acl.require(org,"ADMIN");
   ops.db.update("""
    insert into organization_policies values (?,?,?) on conflict(organization_id) do update
    set responses_enabled=excluded.responses_enabled,local_summary=excluded.local_summary
   """,org,policy.responsesEnabled(),policy.localSummary());
   ops.acl.audit().log(org,ops.acl.actor(),"POLICY_CHANGED",org);
   return ops.policy(org);
 }
 @GetMapping({"/response/actions","/approvals"})
 List<Map<String,Object>> queue(@RequestHeader("X-Organization-Id") UUID org,@RequestParam UUID projectId){
   ops.acl.project(org,projectId,null);
   return ops.db.queryForList("""
    select a.*,p.approver_id,p.decision,p.decided_at,a.expires_at<=now() as expired from response_actions a
    left join approvals p on p.action_id=a.id where project_id=? order by a.created_at desc limit 100
   """,projectId);
 }
 @PostMapping("/response/actions")
 Map<String,Object> propose(@RequestHeader("X-Organization-Id") UUID org,@Valid @RequestBody Proposal p,
 @RequestHeader("Idempotency-Key") UUID key){
    var incident=ops.incident(org,p.incidentId(),"INCIDENT_WRITE");
    if("CLOSED".equals(incident.get("status")))throw conflict();
    var id=ops.acl.create(org,key,"ACTION_PROPOSED",p,action->ops.db.update("""
      insert into response_actions(id,organization_id,project_id,incident_id,actor_id,action_type,reason,expected_status)
      values(?,?,?,?,?,?,?,?)
    """,action,org,incident.get("project_id"),p.incidentId(),ops.acl.actor(),p.actionType().name(),p.reason(),incident.get("status")));
    return read(org,id);
 }
 @GetMapping("/response/actions/{id}")
 Map<String,Object> read(@RequestHeader("X-Organization-Id") UUID org,@PathVariable UUID id){
   ops.acl.require(org,null);
   var action=ops.acl.one("select *,expires_at<=now() as expired from response_actions where id=? and organization_id=? for update",id,org);
   ops.acl.project(org,(UUID)action.get("project_id"),null);
   return action;
 }
 @PostMapping("/response/actions/{id}/{operation:approve|reject|execute|dry-run}")
 Map<String,Object> process(@RequestHeader("X-Organization-Id") UUID org,@PathVariable UUID id,@PathVariable String operation){
    var a=read(org,id);
    UUID actor=ops.acl.actor();
    UUID project=(UUID)a.get("project_id");
    UUID proposer=(UUID)a.get("actor_id");
    boolean dry=operation.equals("dry-run");
    ops.acl.project(org,project,dry?"INCIDENT_WRITE":"APPROVE");
    if(operation.equals("execute")&&a.get("status").equals("VERIFIED"))return a;
    var incident=ops.acl.one("select status from incidents where id=? for update",a.get("incident_id"));
    ops.db.update("insert into organization_policies(organization_id) values(?) on conflict do nothing",org);
    var policy=ops.acl.one("select responses_enabled from organization_policies where organization_id=? for share",org);
    boolean eligible=Boolean.TRUE.equals(policy.get("responses_enabled"))&&Boolean.FALSE.equals(a.get("expired"))&&
        incident.get("status").equals(a.get("expected_status"))&&ops.allowed(org,project,proposer,"INCIDENT_WRITE");
    if(dry)return Map.of("eligible",eligible,"scope","LOCAL_ONLY","effect",a.get("action_type"),"expected_status",a.get("expected_status"));
    if(actor.equals(proposer))throw denied();
    if(!eligible&&!operation.equals("reject"))throw conflict();
    if(!operation.equals("execute")){
       if(!"PENDING".equals(a.get("status"))) throw conflict();
       String state=operation.equals("approve")?"APPROVED":"REJECTED";
       ops.db.update("insert into approvals(action_id,approver_id,decision) values(?,?,?)",id,actor,state);
       ops.db.update("update response_actions set status=? where id=?",state,id);
       ops.acl.audit().log(org,actor,"ACTION_"+state,id);
    }else{
       if(!"APPROVED".equals(a.get("status")))throw conflict();
       UUID approver=(UUID)ops.acl.one("select approver_id from approvals where action_id=? and decision='APPROVED'",id).get("approver_id");
       if(!ops.allowed(org,project,approver,"APPROVE")) throw denied();
       String effect=switch(Type.valueOf((String)a.get("action_type"))){
         case INTERNAL_TICKET -> "Internal ticket "+id+" · "+a.get("reason");
         case MARK_FOR_REVIEW -> "Review flag for incident "+a.get("incident_id");
         case DIAGNOSTIC -> "Linked evidence records: "+ops.db.queryForObject("select count(*) from incident_evidence where incident_id=?",Integer.class,a.get("incident_id"));
         case MODEL_ROLLBACK_SIMULATION -> {
           var candidate=ops.db.queryForList("""
             select previous.version from monitoring_windows w join model_versions current_v on w.version_id=current_v.id
             join model_versions previous on previous.model_id=current_v.model_id and previous.created_at<current_v.created_at
             where w.incident_id=? order by previous.created_at desc limit 1
           """,String.class,a.get("incident_id"));
           yield "Simulation only. "+(candidate.isEmpty()?"No previous version available.":"Candidate version "+candidate.getFirst())+" No deployment changed.";
         }
       };
       ops.db.update("insert into response_effects(action_id,effect) values(?,?)",id,effect);
       if(!effect.equals(ops.acl.one("select effect from response_effects where action_id=?",id).get("effect")))throw conflict();
       ops.db.update("update response_actions set result=?,executed_at=now(),status='VERIFIED' where id=?",effect,id);
       ops.acl.audit().log(org,actor,"ACTION_VERIFIED",id);
    }
    return read(org,id);
 }
}
