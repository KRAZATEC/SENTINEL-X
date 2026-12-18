package com.sentinelx.telemetry;

import java.util.*;
import java.util.concurrent.TimeUnit;
import jakarta.annotation.PreDestroy;
import org.apache.kafka.clients.producer.*;
import org.apache.kafka.common.serialization.StringSerializer;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class Publisher {
  private final JdbcTemplate db;
  private final KafkaProducer<String,String> kafka = new KafkaProducer<>(Map.of(
    "bootstrap.servers","kafka:9092","acks","all","enable.idempotence",true,
    "max.block.ms",3000,"request.timeout.ms",5000,"delivery.timeout.ms",15000),
    new StringSerializer(),new StringSerializer());

  Publisher(JdbcTemplate db){this.db=db;}

  @Scheduled(fixedDelay=1500)
  void publish(){
    var rows=db.queryForList("select * from monitoring_outbox where published_at is null and failed_at is null and next_attempt<=now() order by created_at limit 25");
    for(var row:rows){
      try{
        kafka.send(new ProducerRecord<>((String)row.get("topic"),Objects.toString(row.get("window_id"),String.valueOf(row.get("investigation_id"))),(String)row.get("payload"))).get(16,TimeUnit.SECONDS);
        db.update("update monitoring_outbox set published_at=now() where id=?",row.get("id"));
      } catch(InterruptedException e){Thread.currentThread().interrupt();return;}
      catch(Exception e){
        db.update("update monitoring_outbox set attempts=attempts+1, next_attempt=now()+((power(2,least(attempts,7))+random())*interval '1 second'), failed_at=case when attempts>=7 then now() end where id=?",row.get("id"));
        LoggerFactory.getLogger(Publisher.class).warn("Outbox pending {} {}",row.get("id"),e.getClass().getSimpleName());
        return;
      }
    }
  }
  @PreDestroy void close(){kafka.close(java.time.Duration.ofSeconds(3));}
}

