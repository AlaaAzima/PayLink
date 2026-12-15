package com.example.paylink.fraud.exception;

/**
 * Thrown when a Fraud Checks provider returns missing or invalid data or fails unexpectedly.
 */
public class InvalidFraudProviderDataException extends RuntimeException {

    public InvalidFraudProviderDataException(String message) {
        super(message);
    }

    public InvalidFraudProviderDataException(String message, Throwable cause) {
        super(message, cause);
    }
}
