package com.sentinelx.telemetry;

import com.fasterxml.jackson.databind.*;
import com.sentinelx.common.Access;
import static com.sentinelx.common.Access.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.slf4j.MDC;

@Service
class Windows {
  final Access acl;
  final JdbcTemplate db;
  private final String topic;
  Windows(Access acl,@Value("${PREDICTION_TOPIC:telemetry.predictions.v1}") String topic){
    this.acl=acl;db=acl.db();this.topic=topic;
  }

  JsonNode parse(Object text){
    try{return acl.mapper().readTree(text.toString());}
    catch(Exception e){throw invalid();}
  }

  Map<String,Object> version(UUID org,UUID version,String permission){
    acl.require(org,null);
    var row=acl.one("select * from model_versions where organization_id=? and id=?",org,version);
    acl.project(org,(UUID)row.get("project_id"),permission);
    return row;
  }

  void enqueue(UUID window,String type,String target){
    var scope=acl.one("""
      select w.correlation_id,w.revision,v.organization_id,v.project_id,v.model_id,v.version
      from monitoring_windows w join model_versions v on w.version_id=v.id where w.id=?
      """,window);
    UUID event=UUID.randomUUID();
    var envelope=Map.of("event_id",event,"event_type",type,"event_version",1,
       "organization_id",scope.get("organization_id"),"project_id",scope.get("project_id"),
       "correlation_id",scope.get("correlation_id"),"source","sentinel-api","occurred_at",Instant.now().toString(),
       "data",Map.of("window_id",window,"revision",scope.get("revision"),"model_id",scope.get("model_id"),"model_version",scope.get("version")));
    db.update("insert into monitoring_outbox(id,window_id,topic,payload) values(?,?,?,?)",event,window,target,acl.json(envelope));
  }

  void submit(UUID window){enqueue(window,"PREDICTIONS",topic);}
  String resultTopic(String name){return topic.equals("telemetry.predictions.v1")?name:topic+".results";}

  void finish(UUID window,int revision,JsonNode result){
    var row=acl.one("""
      select w.*,v.organization_id,v.project_id,v.version,m.name from monitoring_windows w
      join model_versions v on w.version_id=v.id join monitored_models m on v.model_id=m.id
      where w.id=? for update of w
      """,window);
    if(row.get("result")!=null || !row.get("revision").equals(revision))return;
    String state=result.path("state").asText();
    if(!Set.of("HEALTHY","DRIFT","INSUFFICIENT_DATA","INVALID").contains(state)) throw invalid();
    if(!state.equals("INVALID") && (!result.path("metrics").isObject() || !result.path("drift").isArray() ||
        !result.path("anomalies").isObject())) throw invalid();
    var report=acl.json(result);
    if(report.length()>1000000) throw invalid();
    db.update("insert into monitoring_results(window_id,revision,report) values(?,?,?::jsonb)",window,revision,report);
    UUID incident=(UUID)row.get("incident_id");
    if("DRIFT".equals(state)&&incident==null){
      incident=UUID.randomUUID();
      UUID org=(UUID)row.get("organization_id");
      Object project=row.get("project_id");
      String title="Feature drift · "+row.get("name")+" / "+row.get("version");
      db.update("""
        insert into incidents(id,organization_id,project_id,title,severity)
        values(?,?,?,left(?,128),'MEDIUM')
        """,incident,org,project,title);
      db.update("""
        insert into incident_evidence(id,organization_id,project_id,incident_id,source_ref,evidence_type)
        values(?,?,?,?,?,'DRIFT_REPORT')
        """,UUID.randomUUID(),org,project,incident,"monitoring/"+window+"/"+revision);
      acl.audit().log(org,null,"DRIFT_INCIDENT_OPENED",incident);
      enqueue(window,"MODEL_DRIFT_DETECTED",resultTopic("model.drift.detected.v1"));
    }
    db.update("update monitoring_windows set result=?::jsonb,incident_id=? where id=?",report,incident,window);
    enqueue(window,"MONITORING_EVALUATED",resultTopic("monitoring.evaluated.v1"));
  }
}
