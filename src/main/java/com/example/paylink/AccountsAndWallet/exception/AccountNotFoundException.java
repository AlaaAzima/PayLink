package com.example.paylink.AccountsAndWallet.exception;

/**
 * Thrown when a requested customer, agent, or wallet cannot be found.
 */
public class AccountNotFoundException extends RuntimeException {

    public AccountNotFoundException(String message) {
        super(message);
    }
}
