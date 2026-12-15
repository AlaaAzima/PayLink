package com.example.paylink.AccountsAndWallet.exception;

/**
 * Thrown when a requested ledger operation violates currency, owner, or amount invariants.
 */
public class InvalidLedgerOperationException extends RuntimeException {

    public InvalidLedgerOperationException(String message) {
        super(message);
    }
}
