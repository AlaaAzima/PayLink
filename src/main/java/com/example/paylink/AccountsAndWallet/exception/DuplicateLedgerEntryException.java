package com.example.paylink.AccountsAndWallet.exception;

/**
 * Thrown when a financial event reference collides with an existing incompatible ledger entry.
 */
public class DuplicateLedgerEntryException extends RuntimeException {

    public DuplicateLedgerEntryException(String message) {
        super(message);
    }
}
