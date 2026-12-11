package com.example.paylink.fraud.provider;
import java.math.BigDecimal;

public interface DailyPaymentProvider {
    
    BigDecimal getTodayPaymentsTotal(String accountId);
}
