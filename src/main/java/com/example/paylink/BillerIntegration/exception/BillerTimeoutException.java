package com.example.paylink.BillerIntegration.exception;

public class BillerTimeoutException extends RuntimeException {
    public BillerTimeoutException(String message, Throwable cause) { super(message, cause); }
}
