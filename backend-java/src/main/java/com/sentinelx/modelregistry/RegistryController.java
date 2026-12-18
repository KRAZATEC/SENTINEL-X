package com.sentinelx.modelregistry;

import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/v1")
class RegistryController {
 private final RegistryService service;
 RegistryController(RegistryService service){this.service=service;}
 record Model(@NotBlank @Size(max=100) String name,@NotBlank @Size(max=80) String framework){}
record Version(@NotBlank @Pattern(regexp="[A-Za-z0-9._-]{1,80}") String version,
 @NotEmpty @Size(max=256) Map<@Pattern(regexp="[A-Za-z_][A-Za-z0-9_]{0,63}") String,@NotNull FeatureType> inputSchema,
 @Size(max=512) @Pattern(regexp="s3://[A-Za-z0-9./_-]+") String artifactUri){}
enum FeatureType {NUMBER,STRING,BOOLEAN}
 @PostMapping("/models")
 Map<String,Object> create(@RequestHeader("X-Organization-Id") UUID org, @RequestParam UUID projectId, @Valid @RequestBody Model data, @RequestHeader(value="Idempotency-Key",required=false) UUID key){return service.create(org,projectId,data,key);}
 @GetMapping("/models")
 List<Map<String,Object>> list(@RequestHeader("X-Organization-Id") UUID org, @RequestParam UUID projectId, @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size){return service.list(org,projectId,page,size);}
 @GetMapping("/models/{id}")
 Map<String,Object> get(@RequestHeader("X-Organization-Id") UUID org, @PathVariable UUID id){return service.get(org,id,false);}
 @PatchMapping("/models/{id}")
 Map<String,Object> update(@RequestHeader("X-Organization-Id") UUID org, @PathVariable UUID id, @Valid @RequestBody Model data){return service.update(org,id,data);}
 @PostMapping("/models/{id}/versions")
 Map<String,Object> addVersion(@RequestHeader("X-Organization-Id") UUID org, @PathVariable UUID id, @Valid @RequestBody Version data, @RequestHeader(value="Idempotency-Key",required=false) UUID key){return service.addVersion(org,id,data,key);}
 @GetMapping("/models/{id}/versions")
 List<Map<String,Object>> versions(@RequestHeader("X-Organization-Id") UUID org, @PathVariable UUID id, @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size){return service.versions(org,id,page,size);}
}
