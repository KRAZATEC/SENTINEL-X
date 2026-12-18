package com.sentinelx.operations;

import com.sentinelx.common.Access;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.MDC;
import java.time.Instant;

@Service
class Operations {
 final Access acl;
 final JdbcTemplate db;
 final String requestTopic;
 final String completionTopic;
 Operations(Access acl,@Value("${PREDICTION_TOPIC:telemetry.predictions.v1}") String channel){
  this.acl=acl;db=acl.db();
  boolean local=channel.equals("telemetry.predictions.v1");
  requestTopic=local?"investigation.requested.v1":channel+".investigations";
  completionTopic=local?"investigation.completed.v1":channel+".completed";
 }
 Map<String,Object> incident(UUID org,UUID id,String permission){
  acl.require(org,null);
  var row=acl.one("select * from incidents where organization_id=? and id=?",org,id);
  acl.project(org,(UUID)row.get("project_id"),permission);
  return row;
 }
 JsonNode parse(Object data){
  try{return acl.mapper().readTree(data.toString());}
  catch(Exception e){throw new IllegalStateException(e);}
 }
 void enqueue(UUID org,UUID project,UUID job,boolean done){
   UUID event=UUID.randomUUID();
   String type=done?"INVESTIGATION_COMPLETED":"INVESTIGATION_REQUESTED";
   var envelope=Map.of("event_id",event,"event_type",type,"event_version",1,
       "organization_id",org,"project_id",project,"correlation_id",MDC.get("correlationId"),
       "source","sentinel-api","occurred_at",Instant.now().toString(),"data",Map.of("investigation_id",job));
   db.update("insert into monitoring_outbox(id,investigation_id,topic,payload) values(?,?,?,?)",event,job,done?completionTopic:requestTopic,acl.json(envelope));
 }
 boolean allowed(UUID org,UUID project,UUID user,String permission){
  return Boolean.TRUE.equals(db.queryForObject("""
   select exists(select 1 from organization_members m join role_permissions r on m.role=r.role
    where m.organization_id=? and m.user_id=? and r.permission=? and
    (m.role='ORG_ADMIN' or exists(select 1 from project_members g where g.user_id=m.user_id and g.project_id=?)))
   """,Boolean.class,org,user,permission,project));
 }
 Map<String,Object> policy(UUID org){
   return acl.one("""
    select coalesce(responses_enabled,true) responses_enabled,coalesce(local_summary,false) local_summary
    from (select ?::uuid organization_id) o left join organization_policies using(organization_id)
    """,org);
 }
}
