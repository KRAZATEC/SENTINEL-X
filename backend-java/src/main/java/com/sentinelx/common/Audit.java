package com.sentinelx.common;

import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public record Audit(JdbcTemplate db) {
  public void log(UUID org,UUID actor,String action,UUID resource){
    db.update("insert into audit_logs(organization_id,actor_id,action,resource_id,correlation_id) values(?,?,?,?,?)",
       org,actor,action,resource,UUID.fromString(MDC.get("correlationId")));
  }
}
