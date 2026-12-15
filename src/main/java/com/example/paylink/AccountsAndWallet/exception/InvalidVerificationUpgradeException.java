package com.example.paylink.AccountsAndWallet.exception;

/**
 * Thrown when a customer verification upgrade violates tier or state rules.
 */
public class InvalidVerificationUpgradeException extends RuntimeException {

    public InvalidVerificationUpgradeException(String message) {
        super(message);
    }
}
