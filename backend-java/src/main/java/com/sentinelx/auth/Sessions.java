package com.sentinelx.auth;

import com.sentinelx.common.Audit;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class Sessions {
  private final Users users;
  private final JdbcTemplate db;
  private final JwtEncoder encoder;
  private final BCryptPasswordEncoder passwords;
  private final StringRedisTemplate redis;
  private final Audit audit;
  private final String dummy;
  private static final SecureRandom RANDOM=new SecureRandom();

  Sessions(Users users,JdbcTemplate db,JwtEncoder encoder,BCryptPasswordEncoder passwords,StringRedisTemplate redis,Audit audit){
    this.users=users;this.db=db;this.encoder=encoder;this.passwords=passwords;this.redis=redis;this.audit=audit;
    this.dummy=passwords.encode(UUID.randomUUID().toString());
  }

  record Tokens(String access,String refresh){}
  record Identity(UUID id,String email){}
  record Stored(UUID session, UUID user, boolean used){}

  private static String digest(String value){
    try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}
    catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
  }

  void limit(String key,int max){
    var count=redis.opsForValue().increment(key);
    if(Long.valueOf(1).equals(count)) redis.expire(key,Duration.ofMinutes(10));
    if(count==null || count>max) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
  }

  @Transactional(noRollbackFor=ResponseStatusException.class)
  public Tokens authenticate(String email,String password,boolean register,String origin){
    limit("auth:source:"+digest(origin),100);
    if(password.getBytes(StandardCharsets.UTF_8).length>72) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    email=email.toLowerCase(Locale.ROOT);
    String key="auth:account:"+digest(email);
    User user;
    if(register){
      user=users.saveAndFlush(new User(email,passwords.encode(password)));
      audit.log(null,user.id,"ACCOUNT_CREATED",user.id);
    } else {
      limit(key,5);
      user=users.findByEmail(email).orElse(null);
      if(!passwords.matches(password,user==null?dummy:user.password)||user==null){
        audit.log(null,user==null?null:user.id,"LOGIN_FAILED",null);
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
      }
      redis.delete(key);
    }
    UUID sid=UUID.randomUUID();
    db.update("insert into refresh_sessions(id,user_id,expires_at) values(?,?,now()+interval '7 days')",sid,user.id);
    audit.log(null,user.id,"LOGIN",sid);
    return issue(user.id,sid);
  }

  private Tokens issue(UUID uid,UUID sid){
    byte[] bytes=new byte[32];RANDOM.nextBytes(bytes);
    String raw=HexFormat.of().formatHex(bytes);
    db.update("insert into refresh_tokens(digest,session_id) values(?,?)",digest(raw),sid);
    Instant now=Instant.now();
    var claims=JwtClaimsSet.builder().issuer("sentinel-api").subject(uid.toString()).audience(List.of("sentinel-console"))
      .issuedAt(now).expiresAt(now.plusSeconds(600)).id(UUID.randomUUID().toString()).claim("sid",sid.toString()).build();
    var header=JwsHeader.with(MacAlgorithm.HS256).build();
    return new Tokens(encoder.encode(JwtEncoderParameters.from(header,claims)).getTokenValue(),raw);
  }

  @Transactional(noRollbackFor=ResponseStatusException.class)
  public Tokens rotate(String raw){
    String hash=digest(raw);
    var rows=db.query("""
      select s.id,s.user_id,t.used_at is not null from refresh_sessions s
      join refresh_tokens t on t.session_id=s.id where t.digest=? and s.revoked_at is null
      and s.expires_at>now() for update of s,t
      """,(r,n)->new Stored(r.getObject(1,UUID.class),r.getObject(2,UUID.class),r.getBoolean(3)),hash);
    if(rows.isEmpty()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    Stored session=rows.getFirst();
    if(session.used()){
      revoke(session.user(),session.session(),"REFRESH_REPLAY");
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
    db.update("update refresh_tokens set used_at=now() where digest=?",hash);
    audit.log(null,session.user(),"REFRESH_ROTATED",session.session());
    return issue(session.user(),session.session());
  }

  @Transactional
  public void revoke(UUID uid,UUID sid,String event){
    db.update("update refresh_sessions set revoked_at=now() where id=? and user_id=?",sid,uid);
    audit.log(null,uid,event,sid);
  }

  Identity identity(UUID id){
    var user=users.findById(id).orElseThrow();
    return new Identity(id,user.email);
  }
}
