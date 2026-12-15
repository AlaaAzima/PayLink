package com.example.paylink.AccountsAndWallet.exception;

/**
 * Thrown when a simulated card top-up payment is declined.
 */
public class CardPaymentDeclinedException extends RuntimeException {

    public CardPaymentDeclinedException(String message) {
        super(message);
    }
}
