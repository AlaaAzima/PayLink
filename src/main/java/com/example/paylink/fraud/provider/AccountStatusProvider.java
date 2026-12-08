package com.example.paylink.fraud.provider;

public interface AccountStatusProvider {

    boolean isBlocked(String accountId);
}