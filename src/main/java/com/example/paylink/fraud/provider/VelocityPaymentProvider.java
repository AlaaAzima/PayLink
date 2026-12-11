package com.example.paylink.fraud.provider;

public interface VelocityPaymentProvider {

    int getPaymentCountInLastMinute(String accountId);

    boolean isTemporarilyBlocked(String accountId);

    void blockAccountForTenMinutes(String accountId);
}
