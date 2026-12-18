package com.sentinelx;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class FoundationController {
  private final Probes probes;

  FoundationController(Probes probes) {
    this.probes = probes;
  }

  @GetMapping("/health/live")
  Map<String, String> live() {
    return Map.of("status", "UP");
  }

  @GetMapping("/health/ready")
  ResponseEntity<FoundationStatus> ready() {
    var snapshot = probes.latest();
    return ResponseEntity.status(snapshot.ready() ? 200 : 503).body(snapshot);
  }

  @GetMapping("/api/v1/system/status")
  FoundationStatus status() {
    return probes.latest();
  }
}
