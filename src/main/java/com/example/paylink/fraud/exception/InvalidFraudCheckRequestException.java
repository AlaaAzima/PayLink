package com.example.paylink.fraud.exception;

/**
 * Thrown when a {@code FraudCheckRequest} fails input, amount, or monetary precision validation.
 */
public class InvalidFraudCheckRequestException extends IllegalArgumentException {

    public InvalidFraudCheckRequestException(String message) {
        super(message);
    }
}
