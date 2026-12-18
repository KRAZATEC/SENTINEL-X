package com.sentinelx.incidents;

import static com.sentinelx.common.Access.*;
import com.sentinelx.common.Access;
import com.sentinelx.incidents.IncidentController.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class IncidentService {
 private final Access acl;
 IncidentService(Access acl){this.acl=acl;}
 private static final String BASE="""
   select i.*,array(select e.id from incident_evidence e where e.incident_id=i.id order by e.id)::text as refs
   from incidents i where i.organization_id=?
   """;
 private Map<String,Object> view(Map<String,Object> row){
   String refs=(String)row.remove("refs");
   row.put("evidence_ids",refs.equals("{}")?List.of():Arrays.asList(refs.substring(1,refs.length()-1).split(",")));
   return row;
 }
 Map<String,Object> get(UUID org,UUID id){
   acl.require(org,null);
   var row=acl.one(BASE+" and i.id=?",org,id);
   acl.project(org,(UUID)row.get("project_id"),null);
   return view(row);
 }
 List<Map<String,Object>> list(UUID org,UUID project,int page,int size){
   acl.project(org,project,null);
   return acl.db().queryForList(BASE+" and i.project_id=? order by i.created_at desc,i.id limit ? offset ?",org,project,size,offset(page,size)).stream().map(this::view).toList();
 }
 Map<String,Object> open(UUID org,UUID project,NewIncident data,UUID key){
   acl.project(org,project,"INCIDENT_WRITE");
   var id=acl.create(org,key,"INCIDENT_OPENED",List.of(project,data),iid->acl.db().update(
     "insert into incidents(id,organization_id,project_id,title,severity) values(?,?,?,?,?)",iid,org,project,data.title().strip(),data.severity().name()));
   return get(org,id);
 }
 Map<String,Object> transition(UUID org,UUID id,Transition change){
   var incident=get(org,id);
   UUID project=(UUID)incident.get("project_id");
   acl.project(org,project,"INCIDENT_WRITE");
   var current=Stage.valueOf((String)incident.get("status"));
   if(!current.permits(change.status())) throw conflict();
   if(change.ownerId()!=null){
     acl.one("""
      select m.user_id from organization_members m
      join role_permissions r on r.role=m.role and r.permission='INCIDENT_WRITE'
      where m.organization_id=? and m.user_id=? and (m.role='ORG_ADMIN' or exists(
        select 1 from project_members p where p.project_id=? and p.user_id=m.user_id))
      """,org,change.ownerId(),project);
   }
   if(acl.db().update("update incidents set status=?,owner_id=coalesce(?,owner_id) where organization_id=? and id=? and status=?",
      change.status().name(),change.ownerId(),org,id,current.name())!=1) throw conflict();
   acl.audit().log(org,acl.actor(),"INCIDENT_"+change.status(),id);
   return get(org,id);
 }
 List<Map<String,Object>> evidence(UUID org,UUID id,int page,int size){
   get(org,id);
   return acl.db().queryForList("select * from incident_evidence where organization_id=? and incident_id=? order by created_at,id limit ? offset ?",org,id,size,offset(page,size));
 }
}
