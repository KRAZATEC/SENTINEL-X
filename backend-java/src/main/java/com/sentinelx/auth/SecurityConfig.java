package com.sentinelx.auth;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.sentinelx.common.Errors;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.*;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
class SecurityConfig {
  @Bean BCryptPasswordEncoder passwords(){return new BCryptPasswordEncoder(12);}
  @Bean SecretKeySpec signingKey(@Value("${JWT_SECRET}") String secret){
    if(!secret.matches("[a-fA-F0-9]{64}")) throw new IllegalStateException("Expected 32-byte JWT_SECRET");
    return new SecretKeySpec(HexFormat.of().parseHex(secret),"HmacSHA256");
  }

  @Bean JwtEncoder encoder(SecretKeySpec key){return new NimbusJwtEncoder(new ImmutableSecret<>(key));}

  @Bean JwtDecoder decoder(SecretKeySpec key,JdbcTemplate db){
    var decoder=NimbusJwtDecoder.withSecretKey(key).build();
    OAuth2TokenValidator<Jwt> active=jwt->{
      if(jwt.getAudience()!=null && jwt.getAudience().contains("sentinel-console")
        && jwt.getExpiresAt()!=null && jwt.getExpiresAt().isAfter(java.time.Instant.now())
        && Boolean.TRUE.equals(db.queryForObject("""
         select exists(select 1 from refresh_sessions where id=? and user_id=?
            and revoked_at is null and expires_at>now())
         """,Boolean.class,UUID.fromString(jwt.getClaimAsString("sid")),UUID.fromString(jwt.getSubject()))))
        return OAuth2TokenValidatorResult.success();
      return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
    };
    decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer("sentinel-api"),active));
    return decoder;
  }

  @Bean SecurityFilterChain chain(HttpSecurity http,Errors errors) throws Exception {
    AuthenticationEntryPoint unauthorized=(req,res,e)->errors.write(res,401);
    return http.sessionManagement(c->c.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .requestCache(c->c.disable())
      // No CORS. Bearers are explicit, cookie endpoints require a non-simple header.
      .csrf(c->c.disable())
      .addFilterBefore(new OncePerRequestFilter(){
        protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
            throws ServletException,IOException {
          String correlation=UUID.randomUUID().toString();
          try(var r=MDC.putCloseable("requestId",UUID.randomUUID().toString());
              var c=MDC.putCloseable("correlationId",correlation)){
            res.setHeader("X-Correlation-Id",correlation);
            if(!Set.of("GET","HEAD","OPTIONS").contains(req.getMethod()) &&
               (!"1".equals(req.getHeader("X-Sentinel-Request")) ||
                 "cross-site".equals(req.getHeader("Sec-Fetch-Site")))){
              errors.write(res,403);return;
            }
            chain.doFilter(req,res);
          }
        }
      },SecurityContextHolderFilter.class)
      .authorizeHttpRequests(c->c.requestMatchers("/health/live","/health/ready","/api/v1/system/status",
        "/actuator/prometheus","/internal/monitoring/**","/internal/cortex/**","/api/v1/telemetry/predictions","/v3/api-docs","/api/v1/auth/register","/api/v1/auth/login","/api/v1/auth/refresh")
        .permitAll().anyRequest().authenticated())
      .exceptionHandling(c->c.authenticationEntryPoint(unauthorized))
      .oauth2ResourceServer(c->c.jwt(j->{}).authenticationEntryPoint(unauthorized))
      .build();
  }
}


