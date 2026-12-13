package com.example.paylink.AccountsAndWallet.exception;

import com.example.paylink.AccountsAndWallet.dto.ApiErrorResponse;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Scoped exception handler translating AccountsAndWallet exceptions into sanitized HTTP error
 * responses.
 */
@RestControllerAdvice(basePackages = "com.example.paylink.AccountsAndWallet.controller")
public class AccountsExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(AccountsExceptionHandler.class);

    @ExceptionHandler(DuplicateAccountException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicateAccount(
            DuplicateAccountException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(), null);
    }

    @ExceptionHandler({
        AccountBlockedException.class,
        InvalidVerificationUpgradeException.class,
        InsufficientBalanceException.class,
        DuplicateLedgerEntryException.class,
        ImmutableLedgerException.class
    })
    public ResponseEntity<ApiErrorResponse> handleConflict(
            RuntimeException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(), null);
    }

    @ExceptionHandler(AccountNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(
            AccountNotFoundException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI(), null);
    }

    @ExceptionHandler(UnauthorizedWalletAccessException.class)
    public ResponseEntity<ApiErrorResponse> handleUnauthorized(
            UnauthorizedWalletAccessException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.FORBIDDEN, ex.getMessage(), request.getRequestURI(), null);
    }

    @ExceptionHandler(CardPaymentDeclinedException.class)
    public ResponseEntity<ApiErrorResponse> handleCardDeclined(
            CardPaymentDeclinedException ex, HttpServletRequest request) {
        return buildResponse(
                HttpStatus.PAYMENT_REQUIRED, ex.getMessage(), request.getRequestURI(), null);
    }

    @ExceptionHandler(InvalidLedgerOperationException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidLedgerOperation(
            InvalidLedgerOperationException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.BAD_REQUEST, ex.getMessage(), request.getRequestURI(), null);
    }

    @ExceptionHandler(VerificationLevelNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingConfig(
            VerificationLevelNotFoundException ex, HttpServletRequest request) {
        return buildResponse(
                HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage(), request.getRequestURI(), null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.put(error.getField(), error.getDefaultMessage());
        }
        return buildResponse(
                HttpStatus.BAD_REQUEST,
                "Validation failed",
                request.getRequestURI(),
                fieldErrors);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleMalformedJson(
            HttpMessageNotReadableException ex, HttpServletRequest request) {
        log.debug("Malformed request body on {}", request.getRequestURI(), ex);
        return buildResponse(
                HttpStatus.BAD_REQUEST,
                "Malformed or unreadable JSON request body",
                request.getRequestURI(),
                null);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingParameter(
            MissingServletRequestParameterException ex, HttpServletRequest request) {
        return buildResponse(
                HttpStatus.BAD_REQUEST,
                "Missing required request parameter: " + ex.getParameterName(),
                request.getRequestURI(),
                null);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleIllegalArgument(
            IllegalArgumentException ex, HttpServletRequest request) {
        return buildResponse(
                HttpStatus.BAD_REQUEST, ex.getMessage(), request.getRequestURI(), null);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        log.debug("Parameter type mismatch on {}", request.getRequestURI(), ex);
        String paramName = ex.getName() != null ? ex.getName() : "unknown";
        return buildResponse(
                HttpStatus.BAD_REQUEST,
                "Invalid value for parameter '" + paramName + "'",
                request.getRequestURI(),
                null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiErrorResponse> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        String message = ex.getMethod() != null
                ? "HTTP method '" + ex.getMethod() + "' is not supported for this endpoint"
                : "HTTP method is not supported for this endpoint";
        return buildResponse(
                HttpStatus.METHOD_NOT_ALLOWED, message, request.getRequestURI(), null);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiErrorResponse> handleMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException ex, HttpServletRequest request) {
        return buildResponse(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "Unsupported media type",
                request.getRequestURI(),
                null);
    }

    @ExceptionHandler(ServletRequestBindingException.class)
    public ResponseEntity<ApiErrorResponse> handleServletRequestBinding(
            ServletRequestBindingException ex, HttpServletRequest request) {
        log.debug("Request binding failure on {}", request.getRequestURI(), ex);
        HttpStatus status = resolveErrorResponseStatus(ex);
        if (status != null && status.is4xxClientError()) {
            return buildResponse(
                    status,
                    "Invalid or missing request parameters or headers",
                    request.getRequestURI(),
                    null);
        }
        log.error("Unhandled servlet binding exception for request {}",
                request.getRequestURI(), ex);
        return buildResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected internal error occurred",
                request.getRequestURI(),
                null);
    }

    @ExceptionHandler(ServletException.class)
    public ResponseEntity<ApiErrorResponse> handleServletException(
            ServletException ex, HttpServletRequest request) {
        HttpStatus status = resolveErrorResponseStatus(ex);
        if (status != null && status.is4xxClientError()) {
            log.debug("Servlet client error {} on {}", status.value(), request.getRequestURI(), ex);
            return buildResponse(status, status.getReasonPhrase(), request.getRequestURI(), null);
        }
        log.error("Unhandled servlet exception for request {}", request.getRequestURI(), ex);
        return buildResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected internal error occurred",
                request.getRequestURI(),
                null);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpectedException(
            Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception for request {}", request.getRequestURI(), ex);
        return buildResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected internal error occurred",
                request.getRequestURI(),
                null);
    }

    private HttpStatus resolveErrorResponseStatus(Throwable ex) {
        if (ex instanceof ErrorResponse errorResponse) {
            return HttpStatus.resolve(errorResponse.getStatusCode().value());
        }
        return null;
    }

    private ResponseEntity<ApiErrorResponse> buildResponse(
            HttpStatus status,
            String message,
            String path,
            Map<String, String> validationErrors) {
        ApiErrorResponse body = new ApiErrorResponse(
                Instant.now(),
                status.value(),
                status.getReasonPhrase(),
                message,
                path,
                validationErrors
        );
        return ResponseEntity.status(status).body(body);
    }
}
