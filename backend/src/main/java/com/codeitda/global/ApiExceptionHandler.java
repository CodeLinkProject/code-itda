package com.codeitda.global;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.http.converter.HttpMessageNotReadableException;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(ApiExceptionHandler.class);
    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    ResponseEntity<?> missing(org.springframework.web.servlet.resource.NoResourceFoundException ex) {
        return ResponseEntity.status(404).body(Map.of("code","RESOURCE_NOT_FOUND","message","요청한 경로를 찾을 수 없습니다."));
    }
    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    ResponseEntity<?> method(org.springframework.web.HttpRequestMethodNotSupportedException ex) {
        var response=ResponseEntity.status(405);
        if(ex.getSupportedHttpMethods()!=null) response.allow(ex.getSupportedHttpMethods().toArray(org.springframework.http.HttpMethod[]::new));
        return response.body(Map.of("code","METHOD_NOT_ALLOWED","message","지원하지 않는 요청 방식입니다."));
    }
    @ExceptionHandler(com.codeitda.auth.mail.MailRequestLimiter.Limited.class)
    ResponseEntity<?> mailLimited(com.codeitda.auth.mail.MailRequestLimiter.Limited ex) {
        return ResponseEntity.status(ex.status).header("Retry-After",Long.toString(ex.retryAfterSeconds))
            .body(Map.of("code",ex.code,"message",ex.getMessage()));
    }
    @ExceptionHandler(com.codeitda.auth.LoginThrottledException.class)
    ResponseEntity<?> throttled(com.codeitda.auth.LoginThrottledException ex) {
        return ResponseEntity.status(ex.status).header("Retry-After", Long.toString(ex.retryAfterSeconds))
            .body(Map.of("code", ex.code, "message", ex.getMessage()));
    }
    @ExceptionHandler(ApiException.class)
    ResponseEntity<?> handle(ApiException ex) {
        return ResponseEntity.status(ex.status).body(Map.of("code", ex.code, "message", ex.getMessage()));
    }
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class, org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
        org.springframework.web.bind.ServletRequestBindingException.class})
    ResponseEntity<?> invalid(Exception ex) {
        return ResponseEntity.badRequest().body(Map.of("code", "INVALID_REQUEST", "message", "입력값을 확인해주세요."));
    }
    @ExceptionHandler(Exception.class)
    ResponseEntity<?> unexpected(Exception ex) {
        // Exceptions can contain SQL values, mail links and provider secrets. Never return/log those values.
        log.error("Unhandled API exception type: {}",ex.getClass().getSimpleName());
        return ResponseEntity.status(500).body(Map.of("code","INTERNAL_ERROR","message","요청 처리 중 오류가 발생했습니다. 잠시 후 다시 시도해주세요."));
    }
}
