package com.sentinelx.telemetry;

import com.fasterxml.jackson.databind.JsonNode;
import static com.sentinelx.common.Access.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;

@RestController
@RequestMapping("/api/v1")
class MonitoringController {
 private final Ingestion ingest;
 private final Windows store;
 MonitoringController(Ingestion ingest,Windows store){this.ingest=ingest;this.store=store;}
 record Baseline(@NotNull String task,@NotNull JsonNode samples){}
 record Batch(@NotNull UUID batch_id,@NotNull JsonNode events){}
 record Label(JsonNode value,String source){}

 @PostMapping("/versions/{version}/baselines")
 Map<String,UUID> baseline(@RequestHeader("X-Organization-Id") UUID org,@PathVariable UUID version,
    @RequestHeader(value="Idempotency-Key",required=false) UUID key,@Valid @RequestBody Baseline body){
   return Map.of("baseline_id",ingest.baseline(org,version,body.task(),body.samples(),key));
 }
 @PostMapping("/versions/{version}/keys")
 Map<String,Object> issue(@RequestHeader("X-Organization-Id") UUID org,@PathVariable UUID version){
   return ingest.issue(org,version);
 }
 @DeleteMapping("/versions/{version}/keys/{id}")
 @ResponseStatus(HttpStatus.NO_CONTENT)
 void revoke(@RequestHeader("X-Organization-Id") UUID org,@PathVariable UUID version,@PathVariable UUID id){
   ingest.revoke(org,version,id);
 }
 @PostMapping("/telemetry/predictions")
 @ResponseStatus(HttpStatus.ACCEPTED)
 Map<String,Object> accept(@RequestHeader(value="X-Project-Key",defaultValue="") String token,@Valid @RequestBody Batch batch){
   return ingest.accept(token,batch.batch_id(),batch.events());
 }
 @PutMapping("/versions/{version}/labels/{event}")
 @ResponseStatus(HttpStatus.ACCEPTED)
 void label(@RequestHeader("X-Organization-Id") UUID org,@PathVariable UUID version,@PathVariable UUID event,@RequestBody Label label){
   ingest.label(org,version,event,label.value(),label.source());
 }
 @GetMapping("/models/{id}/{view:health|metrics|drift}")
 @Transactional
 List<Map<String,Object>> history(@RequestHeader("X-Organization-Id") UUID org,@PathVariable UUID id,@PathVariable String view,
     @RequestParam(required=false) UUID versionId,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){
   store.acl.require(org,null);
   var model=store.acl.one("select project_id from monitored_models where organization_id=? and id=?",org,id);
   store.acl.project(org,(UUID)model.get("project_id"),null);
   var rows=store.db.queryForList("""
    select w.id,w.created_at,w.incident_id,w.revision,w.baseline_id,w.version_id,v.version,w.result
    from monitoring_windows w join model_versions v on w.version_id=v.id
    where v.organization_id=? and v.model_id=? and (?::uuid is null or v.id=?)
    order by w.created_at desc,w.id limit ? offset ?
    """,org,id,versionId,versionId,size,offset(page,size));
   for(var row:rows){
     Object result=row.remove("result");
     if(result==null){row.put("state","PENDING");continue;}
     JsonNode report=store.parse(result);
     row.put("state",report.path("state"));
     row.put("report",view.equals("health")?report:report.path(view));
   }
   return rows;
 }
 @GetMapping("/monitoring/{id}/{revision}")
 @Transactional
 JsonNode report(@RequestHeader("X-Organization-Id") UUID org,@PathVariable UUID id,@PathVariable int revision){
   var row=store.acl.one("""
      select w.version_id,r.report from monitoring_windows w join monitoring_results r on w.id=r.window_id
      where w.id=? and r.revision=?
      """,id,revision);
   store.version(org,(UUID)row.get("version_id"),null);
   return store.parse(row.get("report"));
 }
}
