package com.example.paylink.AccountsAndWallet.exception;

/**
 * Thrown when an application operation attempts to modify or delete a persisted ledger entry.
 */
public class ImmutableLedgerException extends RuntimeException {

    public ImmutableLedgerException(String message) {
        super(message);
    }
}
