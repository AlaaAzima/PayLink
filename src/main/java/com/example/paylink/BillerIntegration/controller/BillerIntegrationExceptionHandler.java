package com.example.paylink.BillerIntegration.controller;

import com.example.paylink.BillerIntegration.exception.BillerIntegrationException;
import com.example.paylink.BillerIntegration.exception.BillerValidationException;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.example.paylink.BillerIntegration.controller")
public class BillerIntegrationExceptionHandler {
    @ExceptionHandler(BillerValidationException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(BillerValidationException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
                "timestamp", Instant.now().toString(), "status", 400,
                "error", "INVALID_BILLER_REQUEST", "message", ex.getMessage()));
    }

    @ExceptionHandler(BillerIntegrationException.class)
    public ResponseEntity<Map<String, Object>> handle(BillerIntegrationException ex) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of(
                "timestamp", Instant.now().toString(), "status", 502,
                "error", "BILLER_INTEGRATION_ERROR", "message", ex.getMessage()));
    }
}
