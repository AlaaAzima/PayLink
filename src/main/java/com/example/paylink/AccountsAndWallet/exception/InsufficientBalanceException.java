package com.example.paylink.AccountsAndWallet.exception;

/**
 * Thrown when a wallet has insufficient available or held balance for a ledger debit/finalization.
 */
public class InsufficientBalanceException extends RuntimeException {

    public InsufficientBalanceException(String message) {
        super(message);
    }
}
