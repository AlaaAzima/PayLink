package com.example.paylink.AccountsAndWallet.exception;

/**
 * Thrown when a caller attempts to access or operate on a wallet without authorization.
 */
public class UnauthorizedWalletAccessException extends RuntimeException {

    public UnauthorizedWalletAccessException(String message) {
        super(message);
    }
}
