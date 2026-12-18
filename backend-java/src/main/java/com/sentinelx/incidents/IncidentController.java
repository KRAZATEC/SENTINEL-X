package com.sentinelx.incidents;

import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/v1")
class IncidentController {
 private final IncidentService service;
 IncidentController(IncidentService service){this.service=service;}
 enum Severity { LOW, MEDIUM, HIGH, CRITICAL }
record NewIncident(@NotBlank @Size(max=128) String title,@NotNull Severity severity){}
record Transition(@NotNull Stage status,UUID ownerId){}
 @GetMapping("/incidents")
 List<Map<String,Object>> list(@RequestHeader("X-Organization-Id") UUID org, @RequestParam UUID projectId, @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size){return service.list(org,projectId,page,size);}
 @PostMapping("/incidents")
 Map<String,Object> open(@RequestHeader("X-Organization-Id") UUID org, @RequestParam UUID projectId, @Valid @RequestBody NewIncident data, @RequestHeader(value="Idempotency-Key",required=false) UUID key){return service.open(org,projectId,data,key);}
 @GetMapping("/incidents/{id}")
 Map<String,Object> get(@RequestHeader("X-Organization-Id") UUID org, @PathVariable UUID id){return service.get(org,id);}
 @PatchMapping("/incidents/{id}")
 Map<String,Object> change(@RequestHeader("X-Organization-Id") UUID org, @PathVariable UUID id, @Valid @RequestBody Transition data){return service.transition(org,id,data);}
 @GetMapping("/incidents/{id}/evidence")
 List<Map<String,Object>> evidence(@RequestHeader("X-Organization-Id") UUID org, @PathVariable UUID id, @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size){return service.evidence(org,id,page,size);}
}
