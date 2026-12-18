package com.example.paylink.AccountsAndWallet.exception;

/**
 * Thrown when a required verification level configuration record is missing.
 */
public class VerificationLevelNotFoundException extends RuntimeException {

    public VerificationLevelNotFoundException(String message) {
        super(message);
    }
}
