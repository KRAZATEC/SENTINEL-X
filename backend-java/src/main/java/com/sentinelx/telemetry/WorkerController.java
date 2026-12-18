package com.sentinelx.telemetry;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

@RestController
@RequestMapping("/internal/monitoring")
class WorkerController {
 private final Windows store;
 private final byte[] token;
 WorkerController(Windows store,@Value("${SERVICE_TOKEN}") String token){
   this.store=store;this.token=token.getBytes(StandardCharsets.UTF_8);
 }
 private void verify(String provided){
   if(!MessageDigest.isEqual(token,provided.getBytes(StandardCharsets.UTF_8)))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
 }
 @GetMapping("/{id}")
 @Transactional
 ResponseEntity<?> load(@RequestHeader("X-Service-Token") String secret,@PathVariable UUID id,@RequestParam int revision){
   verify(secret);
   var row=store.acl.one("""
      select b.samples,b.task,w.revision,w.result from monitoring_windows w
      join model_baselines b on b.id=w.baseline_id where w.id=? for share of w
      """,id);
   if(row.get("result")!=null||!row.get("revision").equals(revision)) return ResponseEntity.noContent().build();
   var events=store.db.queryForList("select payload::text from prediction_events where window_id=? order by position",String.class,id);
   return ResponseEntity.ok(Map.of("baseline",store.parse(row.get("samples")),"task",row.get("task"),
     "events",events.stream().map(store::parse).toList()));
 }
 @PostMapping("/{id}")
 @Transactional
 @ResponseStatus(HttpStatus.NO_CONTENT)
 void complete(@RequestHeader("X-Service-Token") String secret,@PathVariable UUID id,@RequestParam int revision,@RequestBody JsonNode report){
   verify(secret);
   store.finish(id,revision,report);
 }
}
