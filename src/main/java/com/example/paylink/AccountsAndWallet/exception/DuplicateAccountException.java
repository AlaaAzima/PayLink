package com.example.paylink.AccountsAndWallet.exception;

/**
 * Thrown when registering an account with an identifier or terminal ID that already exists.
 */
public class DuplicateAccountException extends RuntimeException {

    public DuplicateAccountException(String message) {
        super(message);
    }
}
