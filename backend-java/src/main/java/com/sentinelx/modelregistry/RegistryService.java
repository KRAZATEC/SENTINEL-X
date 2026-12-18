package com.sentinelx.modelregistry;

import static com.sentinelx.common.Access.*;
import com.sentinelx.common.Access;
import com.sentinelx.modelregistry.RegistryController.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class RegistryService {
 private final Access acl;
 RegistryService(Access acl){this.acl=acl;}

 Map<String,Object> get(UUID org,UUID id,boolean write){
   acl.require(org,null);
   var model=acl.one("select * from monitored_models where organization_id=? and id=?",org,id);
   acl.project(org,(UUID)model.get("project_id"),write?"MODEL_WRITE":null);
   return model;
 }
 List<Map<String,Object>> list(UUID org,UUID project,int page,int size){
   acl.project(org,project,null);
   return acl.db().queryForList("select * from monitored_models where organization_id=? and project_id=? order by created_at desc,id limit ? offset ?",org,project,size,offset(page,size));
 }
 Map<String,Object> create(UUID org,UUID project,Model data,UUID key){
   acl.project(org,project,"MODEL_WRITE");
   UUID id=acl.create(org,key,"MODEL_CREATED",List.of(project,data),mid->acl.db().update("""
     insert into monitored_models(id,organization_id,project_id,name,framework,owner_id) values(?,?,?,?,?,?)
     """,mid,org,project,data.name().strip(),data.framework().strip(),acl.actor()));
   return get(org,id,false);
 }
 Map<String,Object> update(UUID org,UUID id,Model data){
   get(org,id,true);
   acl.db().update("update monitored_models set name=?,framework=? where organization_id=? and id=?",data.name().strip(),data.framework().strip(),org,id);
   acl.audit().log(org,acl.actor(),"MODEL_UPDATED",id);
   return get(org,id,false);
 }
 private static final String VERSIONS="select id,model_id,organization_id,project_id,version,input_schema::text,artifact_uri,created_at from model_versions where organization_id=? and model_id=?";
 private Map<String,Object> decode(Map<String,Object> version){
   try{version.put("input_schema",acl.mapper().readTree((String)version.get("input_schema")));}
   catch(com.fasterxml.jackson.core.JsonProcessingException ex){throw new IllegalStateException(ex);}
   return version;
 }
 Map<String,Object> addVersion(UUID org,UUID id,Version data,UUID key){
   var model=get(org,id,true);
   UUID vid=acl.create(org,key,"VERSION_REGISTERED",List.of(id,data),v->acl.db().update("""
     insert into model_versions(id,organization_id,project_id,model_id,version,input_schema,artifact_uri)
     values(?,?,?,?,?,cast(? as jsonb),?)
     """,v,org,model.get("project_id"),id,data.version(),acl.json(data.inputSchema()),data.artifactUri()));
   return decode(acl.one(VERSIONS+" and id=?",org,id,vid));
 }
 List<Map<String,Object>> versions(UUID org,UUID id,int page,int size){
   get(org,id,false);
   return acl.db().queryForList(VERSIONS+" order by created_at desc,id limit ? offset ?",org,id,size,offset(page,size)).stream().map(this::decode).toList();
 }
}
