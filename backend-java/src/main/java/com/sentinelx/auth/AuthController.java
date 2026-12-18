package com.sentinelx.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
class AuthController {
  private final Sessions sessions;
  @Value("${REGISTRATION_ENABLED:true}") private boolean registrationEnabled;
  private final boolean secure;
  AuthController(Sessions sessions,@Value("${COOKIE_SECURE:true}") boolean secure){
    this.sessions=sessions;this.secure=secure;
  }
  record Credentials(@NotBlank @Email @Size(max=254) String email,@NotBlank @Size(min=12,max=72) String password){}
  record Access(String accessToken,int expiresIn){}

  private String cookie(String value,long days){
    return ResponseCookie.from("sx_refresh",value).path("/api/v1/auth").httpOnly(true).secure(secure)
      .sameSite("Strict").maxAge(Duration.ofDays(days)).build().toString();
  }

  private ResponseEntity<Access> result(Sessions.Tokens tokens){
    return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE,cookie(tokens.refresh(),7)).body(new Access(tokens.access(),600));
  }

  @PostMapping("/auth/register")
  ResponseEntity<Access> register(@Valid @RequestBody Credentials credentials,HttpServletRequest req){
    if(!registrationEnabled) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    return result(sessions.authenticate(credentials.email(),credentials.password(),true,req.getRemoteAddr()));
  }
  @PostMapping("/auth/login")
  ResponseEntity<Access> login(@Valid @RequestBody Credentials credentials,HttpServletRequest req){
    return result(sessions.authenticate(credentials.email(),credentials.password(),false,req.getRemoteAddr()));
  }
  @PostMapping("/auth/refresh")
  ResponseEntity<Access> refresh(@CookieValue(name="sx_refresh",defaultValue="") String token){
    return result(sessions.rotate(token));
  }
  @PostMapping("/auth/logout")
  ResponseEntity<Void> logout(@AuthenticationPrincipal Jwt jwt){
    sessions.revoke(UUID.fromString(jwt.getSubject()),UUID.fromString(jwt.getClaimAsString("sid")),"LOGOUT");
    return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE,cookie("",0)).build();
  }
  @GetMapping("/users/me")
  Sessions.Identity me(@AuthenticationPrincipal Jwt jwt){
    return sessions.identity(UUID.fromString(jwt.getSubject()));
  }
}
