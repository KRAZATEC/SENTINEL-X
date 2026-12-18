package com.sentinelx.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import org.slf4j.*;
import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class Errors {
  private final ObjectMapper mapper;
  public Errors(ObjectMapper mapper){this.mapper=mapper;}

  private Map<String,Object> body(int code){
    var status=HttpStatus.valueOf(code);
    return Map.of("code",status.name(),"message",status.getReasonPhrase(),
      "request_id",MDC.get("requestId"),"correlation_id",MDC.get("correlationId"),"field_errors",List.of());
  }

  public void write(HttpServletResponse response,int code) throws IOException{
    response.setStatus(code);
    response.setContentType("application/json");
    mapper.writeValue(response.getOutputStream(),body(code));
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<?> handle(Exception e){
    int code=switch(e){
      case org.springframework.web.ErrorResponse error -> error.getStatusCode().value();
      case org.springframework.http.converter.HttpMessageNotReadableException ignored -> 400;
      case org.springframework.beans.TypeMismatchException ignored -> 400;
      case DataIntegrityViolationException ignored -> 409;
      case DataAccessException ignored -> 503;
      default -> 500;
    };
    if(code>=500) LoggerFactory.getLogger(Errors.class).error("Request failed: {}",e.getClass().getName());
    return ResponseEntity.status(code).body(body(code));
  }
}
