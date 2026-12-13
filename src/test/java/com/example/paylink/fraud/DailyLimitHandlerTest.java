package com.example.paylink.fraud;

import com.example.paylink.fraud.chain.DailyLimitHandler;
import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import com.example.paylink.fraud.provider.AccountLimitProvider;
import com.example.paylink.fraud.provider.DailyPaymentProvider;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class DailyLimitHandlerTest {

    private FraudCheckResult checkDailyLimit(
            String todayTotal,
            String dailyLimit,
            String paymentAmount) {

        DailyPaymentProvider dailyProvider =
                accountId -> new BigDecimal(todayTotal);

        AccountLimitProvider limitProvider =
                accountId -> new BigDecimal(dailyLimit);

        DailyLimitHandler handler =
                new DailyLimitHandler(dailyProvider, limitProvider);

        FraudCheckRequest request =
                new FraudCheckRequest(
                        "ACC-1",
                        new BigDecimal(paymentAmount)
                );

        return handler.check(request);
    }

    // Basic Account: Daily limit = 5000 EGP

    @Test
    void shouldAllowBasicAccountJustBelowDailyLimit() {
        FraudCheckResult result =
                checkDailyLimit("4990", "5000", "9.99");

        assertTrue(result.allowed());
    }

    @Test
    void shouldAllowBasicAccountWhenTotalEqualsDailyLimit() {
        FraudCheckResult result =
                checkDailyLimit("4990", "5000", "10");

        assertTrue(result.allowed());
    }

    @Test
    void shouldRejectBasicAccountJustAboveDailyLimit() {
        FraudCheckResult result =
                checkDailyLimit("4990", "5000", "10.01");

        assertFalse(result.allowed());
        assertEquals(
                "Daily payment limit exceeded",
                result.reason()
        );
    }

    // Verified Account: Daily limit = 30000 EGP

    @Test
    void shouldAllowVerifiedAccountJustBelowDailyLimit() {
        FraudCheckResult result =
                checkDailyLimit("29990", "30000", "9.99");

        assertTrue(result.allowed());
    }

    @Test
    void shouldAllowVerifiedAccountWhenTotalEqualsDailyLimit() {
        FraudCheckResult result =
                checkDailyLimit("29990", "30000", "10");

        assertTrue(result.allowed());
    }

    @Test
    void shouldRejectVerifiedAccountJustAboveDailyLimit() {
        FraudCheckResult result =
                checkDailyLimit("29990", "30000", "10.01");

        assertFalse(result.allowed());
        assertEquals(
                "Daily payment limit exceeded",
                result.reason()
        );
    }
}
