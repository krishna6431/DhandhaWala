package com.dhandhawala.common;
import java.time.Instant;import java.util.Map;
import org.springframework.http.HttpStatus;import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;import org.springframework.web.bind.annotation.RestControllerAdvice;
@RestControllerAdvice
public class GlobalExceptionHandler{
 @ExceptionHandler(MethodArgumentNotValidException.class)
 ResponseEntity<Map<String,Object>> validation(MethodArgumentNotValidException ex){return body(HttpStatus.BAD_REQUEST,"Validation failed");}
 @ExceptionHandler(IllegalArgumentException.class)
 ResponseEntity<Map<String,Object>> badRequest(IllegalArgumentException ex){return body(HttpStatus.BAD_REQUEST,ex.getMessage());}
 @ExceptionHandler(Exception.class)
 ResponseEntity<Map<String,Object>> generic(Exception ex){return body(HttpStatus.INTERNAL_SERVER_ERROR,"Something went wrong");}
 private ResponseEntity<Map<String,Object>> body(HttpStatus s,String m){return ResponseEntity.status(s).body(Map.of("status",s.value(),"error",s.getReasonPhrase(),"message",m,"timestamp",Instant.now().toString()));}
}
