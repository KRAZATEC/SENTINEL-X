package com.sentinelx.organizations;

import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/v1")
class TenantController {
 private final TenantService service;
 TenantController(TenantService service){this.service=service;}
 enum Role {ORG_ADMIN, ML_ENGINEER, SECURITY_ANALYST, INCIDENT_RESPONDER, AUDITOR}
 enum Environment {DEVELOPMENT, TEST, STAGING, PRODUCTION}
 record Organization(@NotBlank @Size(max=100) String name){}
 record Membership(@NotBlank @Email @Size(max=254) String email,@NotNull Role role){}
 record Change(@NotNull Role role){}
 record Project(@NotBlank @Size(max=100) String name,@NotNull Environment environment){}
 @GetMapping("/organizations")
 List<Map<String,Object>> organizations(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size){return service.organizations(page,size);}
 @GetMapping("/organizations/{id}")
 Map<String,Object> organization(@PathVariable UUID id){return service.organization(id);}
 @PostMapping("/organizations")
 Map<String,Object> createOrganization(@Valid @RequestBody Organization data, @RequestHeader(value="Idempotency-Key",required=false) UUID key){return service.createOrganization(data.name().strip(),key);}
 @GetMapping("/users")
 List<Map<String,Object>> members(@RequestHeader("X-Organization-Id") UUID org, @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size){return service.members(org,page,size);}
 @PostMapping("/users")
 @ResponseStatus(HttpStatus.NO_CONTENT) void add(@RequestHeader("X-Organization-Id") UUID org, @Valid @RequestBody Membership data){service.add(org,data.email(),data.role().name());}
 @PatchMapping("/users/{userId}")
 @ResponseStatus(HttpStatus.NO_CONTENT) void change(@RequestHeader("X-Organization-Id") UUID org, @PathVariable UUID userId, @Valid @RequestBody Change data){service.change(org,userId,data.role().name());}
 @DeleteMapping("/users/{userId}")
 @ResponseStatus(HttpStatus.NO_CONTENT) void remove(@RequestHeader("X-Organization-Id") UUID org, @PathVariable UUID userId){service.change(org,userId,null);}
 @PutMapping("/projects/{id}/members/{userId}")
 @ResponseStatus(HttpStatus.NO_CONTENT) void grant(@RequestHeader("X-Organization-Id") UUID org, @PathVariable UUID id, @PathVariable UUID userId){service.grant(org,id,userId,true);}
 @DeleteMapping("/projects/{id}/members/{userId}")
 @ResponseStatus(HttpStatus.NO_CONTENT) void revoke(@RequestHeader("X-Organization-Id") UUID org, @PathVariable UUID id, @PathVariable UUID userId){service.grant(org,id,userId,false);}
 @GetMapping("/projects")
 List<Map<String,Object>> projects(@RequestHeader("X-Organization-Id") UUID org, @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size){return service.projects(org,page,size);}
 @GetMapping("/projects/{id}")
 Map<String,Object> project(@RequestHeader("X-Organization-Id") UUID org, @PathVariable UUID id){return service.project(org,id);}
 @PostMapping("/projects")
 Map<String,Object> create(@RequestHeader("X-Organization-Id") UUID org, @Valid @RequestBody Project data, @RequestHeader(value="Idempotency-Key",required=false) UUID key){return service.save(org,null,data.name().strip(),data.environment().name(),key);}
 @PatchMapping("/projects/{id}")
 Map<String,Object> edit(@RequestHeader("X-Organization-Id") UUID org, @PathVariable UUID id, @Valid @RequestBody Project data){return service.save(org,id,data.name().strip(),data.environment().name(),null);}
 @GetMapping("/audit-logs")
 List<Map<String,Object>> audit(@RequestHeader("X-Organization-Id") UUID org, @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size){return service.audit(org,page,size);}
}
