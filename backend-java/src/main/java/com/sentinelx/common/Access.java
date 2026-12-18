package com.sentinelx.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.security.*;
import java.util.function.Consumer;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public record Access(JdbcTemplate db,Audit audit,ObjectMapper mapper) {
  public UUID actor(){return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());}
  public static ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND);}
  public static ResponseStatusException denied(){return new ResponseStatusException(HttpStatus.FORBIDDEN);}
  public static ResponseStatusException conflict(){return new ResponseStatusException(HttpStatus.CONFLICT);}
  public static ResponseStatusException invalid(){return new ResponseStatusException(HttpStatus.BAD_REQUEST);}

  public static int offset(int page,int size){
    if(page<0||page>100000||size<1||size>100) throw invalid();
    return page*size;
  }

  public void require(UUID org,String permission){
    var roles=db.queryForList("select role from organization_members where organization_id=? and user_id=? for share",
        String.class,org,actor());
    if(roles.isEmpty()) throw missing();
    if(permission!=null&&!Boolean.TRUE.equals(db.queryForObject(
       "select exists(select 1 from role_permissions where role=? and permission=?)",
       Boolean.class,roles.getFirst(),permission))) throw denied();
  }

  public void project(UUID org,UUID project,String permission){
    require(org,permission);
    if(!Boolean.TRUE.equals(db.queryForObject("""
      select exists(select 1 from projects p join organization_members m on p.organization_id=m.organization_id
        where p.organization_id=? and p.id=? and m.user_id=? and
        (m.role='ORG_ADMIN' or exists(select 1 from project_members g where g.project_id=p.id and g.user_id=m.user_id)))
      """,Boolean.class,org,project,actor()))) throw missing();
  }

  public Map<String,Object> one(String sql,Object...params){
    return db.queryForList(sql,params).stream().findFirst().orElseThrow(Access::missing);
  }

  public String json(Object data){
    try{return mapper.writeValueAsString(data);}
    catch(com.fasterxml.jackson.core.JsonProcessingException ex){throw invalid();}
  }

  public UUID create(UUID org,UUID key,String action,Object payload,Consumer<UUID> insert){
    UUID id=UUID.randomUUID();
    if(key!=null){
      String hash;
      try{
        hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(
          json(Arrays.asList(org,action,payload)).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
      }catch(NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}
      if(db.update("insert into command_receipts values(?,?,?,?) on conflict do nothing",actor(),key,hash,id)==0){
        var existing=one("select * from command_receipts where actor_id=? and command_id=?",actor(),key);
        if(!hash.equals(existing.get("fingerprint"))) throw conflict();
        return (UUID)existing.get("resource_id");
      }
    }
    insert.accept(id);
    audit.log(org==null?id:org,actor(),action,id);
    return id;
  }
}
