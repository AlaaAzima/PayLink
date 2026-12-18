package com.example.paylink.Reconciliation;

public interface UnknownPaymentResolver {

    void markCompleted(String paymentReference);

    void markFailedAndRefund(String paymentReference);
}