package com.example.paylink.payment.exception;

import java.time.LocalDateTime;
import java.util.Map;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice(basePackages = "com.example.paylink.payment")
public class PaymentExceptionHandler {
    @ExceptionHandler(PaymentNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, Object> handleNotFound(PaymentNotFoundException ex) {
        return body(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler({IllegalArgumentException.class, InvalidPaymentTransitionException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, Object> handleBadRequest(RuntimeException ex) {
        return body(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, Object> handleConflict(OptimisticLockingFailureException ex) {
        return body(HttpStatus.CONFLICT, "Payment was updated concurrently. Reload and retry.");
    }

    private Map<String, Object> body(HttpStatus status, String message) {
        return Map.of("timestamp", LocalDateTime.now(), "status", status.value(),
            "error", status.getReasonPhrase(), "message", message);
    }
}
