package com.sentinelx;

import jakarta.annotation.PreDestroy;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.apache.kafka.clients.admin.Admin;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class Probes {
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
  private final Admin broker = Admin.create(Map.of("bootstrap.servers", "kafka:9092",
      "request.timeout.ms", 2000, "default.api.timeout.ms", 3000));
  private final ExecutorService workers = Executors.newFixedThreadPool(5);
  private final JdbcTemplate sql;
  private final StringRedisTemplate redis;
  private final String token;
  private volatile FoundationStatus latest = new FoundationStatus(Instant.EPOCH, null, Map.of());

  Probes(JdbcTemplate sql, StringRedisTemplate redis, @Value("${SERVICE_TOKEN}") String token) {
    if (token.length() < 32) throw new IllegalArgumentException("Invalid service configuration");
    this.sql = sql;
    this.redis = redis;
    this.token = token;
  }

  FoundationStatus latest() {
    return latest;
  }

  private boolean request(String url, UUID id, boolean authenticate) throws Exception {
    var builder = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(3))
        .header("X-Correlation-Id", id.toString());
    if (authenticate) builder.header("Authorization", "Bearer " + token);
    return http.send(builder.build(), HttpResponse.BodyHandlers.discarding()).statusCode() == 200;
  }

  @Scheduled(fixedDelay = 5000)
  void refresh() throws InterruptedException {
    UUID id = UUID.randomUUID();
    var checks = new LinkedHashMap<String, Callable<Boolean>>();
    checks.put("PostgreSQL", () -> sql.queryForObject("select vector_dims('[1,2]'::vector)", Integer.class) == 2);
    checks.put("Redis", () -> "PONG".equals(redis.execute(
        (org.springframework.data.redis.core.RedisCallback<String>) c -> c.ping())));
    checks.put("Kafka", () -> !broker.describeCluster().nodes().get(3, TimeUnit.SECONDS).isEmpty());
    checks.put("MinIO", () -> request("http://minio:9000/minio/health/ready", id, false));
    checks.put("AI engine", () -> request("http://ai:8000/internal/probe", id, true));
    var results = workers.invokeAll(checks.values(), 4, TimeUnit.SECONDS).iterator();
    var values = new LinkedHashMap<String, Boolean>();
    for (String name : checks.keySet()) {
      try {
        values.put(name, results.next().get());
      } catch (ExecutionException | CancellationException failure) {
        values.put(name, false);
      }
    }
    latest = new FoundationStatus(Instant.now(), id, values);
    LoggerFactory.getLogger(Probes.class).atInfo().addKeyValue("correlationId", id.toString())
        .addKeyValue("checks", values).log("Dependency probe");
  }

  @PreDestroy
  void close() {
    workers.shutdownNow();
    broker.close(Duration.ofSeconds(2));
    http.close();
  }
}
