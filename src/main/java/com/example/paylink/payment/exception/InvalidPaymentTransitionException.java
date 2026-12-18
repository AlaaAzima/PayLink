package com.example.paylink.payment.exception;
public class InvalidPaymentTransitionException extends RuntimeException {
    public InvalidPaymentTransitionException(String message) { super(message); }
}
