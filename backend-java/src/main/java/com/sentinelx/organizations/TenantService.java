package com.sentinelx.organizations;

import com.sentinelx.common.Access;
import static com.sentinelx.common.Access.*;
import java.util.*;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class TenantService {
  private final Access acl;
  private final JdbcTemplate db;
  TenantService(Access acl){this.acl=acl;this.db=acl.db();}

  List<Map<String,Object>> organizations(int page,int size){
    return db.queryForList("""
      select o.*,m.role from organizations o join organization_members m on m.organization_id=o.id
      where m.user_id=? order by o.created_at,o.id limit ? offset ?
      """,acl.actor(),size,offset(page,size));
  }

  Map<String,Object> organization(UUID id){
    acl.require(id,null);
    return acl.one("select * from organizations where id=?",id);
  }

  Map<String,Object> createOrganization(String name,UUID key){
    var org=acl.create(null,key,"ORGANIZATION_CREATED",name,id->{
      db.update("insert into organizations(id,name) values(?,?)",id,name);
      db.update("insert into organization_members values(?,?,'ORG_ADMIN')",id,acl.actor());
    });
    return organization(org);
  }

  List<Map<String,Object>> members(UUID org,int page,int size){
    acl.require(org,"ADMIN");
    return db.queryForList("""
      select u.id,u.email,m.role from users u join organization_members m on m.user_id=u.id
      where m.organization_id=? order by u.email,u.id limit ? offset ?
      """,org,size,offset(page,size));
  }

  void add(UUID org,String email,String role){
    acl.require(org,"ADMIN");
    UUID user=(UUID)acl.one("select id from users where email=?",email.toLowerCase(Locale.ROOT)).get("id");
    db.update("insert into organization_members values(?,?,?)",org,user,role);
    acl.audit().log(org,acl.actor(),"MEMBER_ADDED_"+role,user);
  }

  void change(UUID org,UUID user,String role){
    acl.require(org,"ADMIN");
    if(acl.actor().equals(user)) throw denied();
    int count=role==null?db.update("delete from organization_members where organization_id=? and user_id=?",org,user):
      db.update("update organization_members set role=? where organization_id=? and user_id=?",role,org,user);
    if(count!=1) throw missing();
    acl.audit().log(org,acl.actor(),role==null?"MEMBER_REMOVED":"ROLE_SET_"+role,user);
  }

  void grant(UUID org,UUID project,UUID user,boolean allow){
    acl.project(org,project,"ADMIN");
    acl.one("select user_id from organization_members where organization_id=? and user_id=?",org,user);
    int changed=allow?db.update("insert into project_members values(?,?,?) on conflict do nothing",org,project,user):
      db.update("delete from project_members where organization_id=? and project_id=? and user_id=?",org,project,user);
    if(changed>0) db.update("""
      insert into audit_logs(organization_id,actor_id,action,resource_id,correlation_id,metadata)
      values(?,?,?,?,?,jsonb_build_object('user_id',cast(? as uuid)))
      """,org,acl.actor(),allow?"ACCESS_GRANTED":"ACCESS_REMOVED",project,UUID.fromString(MDC.get("correlationId")),user);
  }

  List<Map<String,Object>> projects(UUID org,int page,int size){
    acl.require(org,null);
    return db.queryForList("""
      select p.* from projects p join organization_members m on p.organization_id=m.organization_id
      where p.organization_id=? and m.user_id=? and (m.role='ORG_ADMIN' or exists(
        select 1 from project_members g where g.project_id=p.id and g.user_id=m.user_id))
      order by p.created_at desc,p.id limit ? offset ?
      """,org,acl.actor(),size,offset(page,size));
  }

  Map<String,Object> project(UUID org,UUID id){
    acl.project(org,id,null);
    return acl.one("select * from projects where organization_id=? and id=?",org,id);
  }

  Map<String,Object> save(UUID org,UUID id,String name,String environment,UUID key){
    acl.require(org,"ADMIN");
    if(id==null){
      id=acl.create(org,key,"PROJECT_CREATED",List.of(name,environment),pid->
         db.update("insert into projects(id,organization_id,name,environment) values(?,?,?,?)",pid,org,name,environment));
    }else{
      acl.project(org,id,"ADMIN");
      db.update("update projects set name=?,environment=? where organization_id=? and id=?",name,environment,org,id);
      acl.audit().log(org,acl.actor(),"PROJECT_UPDATED",id);
    }
    return project(org,id);
  }

  List<Map<String,Object>> audit(UUID org,int page,int size){
    acl.require(org,"AUDIT_READ");
    return db.queryForList("""
      select id,organization_id,actor_id,action,resource_id,occurred_at,correlation_id,metadata::text as metadata
      from audit_logs where organization_id=? order by id desc limit ? offset ?
      """,org,size,offset(page,size));
  }
}
