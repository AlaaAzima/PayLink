package com.example.paylink.BillerIntegration.exception;

public class BillerIntegrationException extends RuntimeException {
    public BillerIntegrationException(String message) { super(message); }
    public BillerIntegrationException(String message, Throwable cause) { super(message, cause); }
}
