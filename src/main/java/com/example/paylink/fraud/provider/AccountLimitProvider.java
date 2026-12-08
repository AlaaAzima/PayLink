package com.example.paylink.fraud.provider;
import java.math.BigDecimal;

public interface AccountLimitProvider {

    BigDecimal getDailyLimit(String accountId);
}
