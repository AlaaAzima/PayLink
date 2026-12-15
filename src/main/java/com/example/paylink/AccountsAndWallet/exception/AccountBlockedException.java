package com.example.paylink.AccountsAndWallet.exception;

/**
 * Thrown when an operation is rejected because the target account is blocked.
 */
public class AccountBlockedException extends RuntimeException {

    public AccountBlockedException(String message) {
        super(message);
    }
}
