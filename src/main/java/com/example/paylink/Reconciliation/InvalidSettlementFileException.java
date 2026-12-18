package com.example.paylink.Reconciliation;

public class InvalidSettlementFileException extends RuntimeException {

    public InvalidSettlementFileException(String message) {
        super(message);
    }
}