package com.example.paylink.fraud;

import com.example.paylink.fraud.chain.DailyLimitHandler;
import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import com.example.paylink.fraud.exception.InvalidFraudCheckRequestException;
import com.example.paylink.fraud.exception.InvalidFraudProviderDataException;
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

    @Test
    void shouldAllowWhenTodayDailyTotalIsZero() {
        FraudCheckResult result = checkDailyLimit("0.00", "5000.00", "250.00");
        assertTrue(result.allowed());
    }

    @Test
    void shouldRejectNullNegativeOrInvalidPrecisionProviderValues() {
        FraudCheckRequest validRequest =
                new FraudCheckRequest("ACC-1", new BigDecimal("100.00"));

        DailyLimitHandler nullTotalHandler = new DailyLimitHandler(
                accountId -> null,
                accountId -> new BigDecimal("5000.00"));
        assertThrows(InvalidFraudProviderDataException.class,
                () -> nullTotalHandler.check(validRequest));

        DailyLimitHandler negativeTotalHandler = new DailyLimitHandler(
                accountId -> new BigDecimal("-1.00"),
                accountId -> new BigDecimal("5000.00"));
        assertThrows(InvalidFraudProviderDataException.class,
                () -> negativeTotalHandler.check(validRequest));

        DailyLimitHandler invalidPrecisionTotalHandler = new DailyLimitHandler(
                accountId -> new BigDecimal("100.123"),
                accountId -> new BigDecimal("5000.00"));
        assertThrows(InvalidFraudProviderDataException.class,
                () -> invalidPrecisionTotalHandler.check(validRequest));

        DailyLimitHandler nullLimitHandler = new DailyLimitHandler(
                accountId -> BigDecimal.ZERO,
                accountId -> null);
        assertThrows(InvalidFraudProviderDataException.class,
                () -> nullLimitHandler.check(validRequest));

        DailyLimitHandler zeroLimitHandler = new DailyLimitHandler(
                accountId -> BigDecimal.ZERO,
                accountId -> BigDecimal.ZERO);
        assertThrows(InvalidFraudProviderDataException.class,
                () -> zeroLimitHandler.check(validRequest));

        DailyLimitHandler negativeLimitHandler = new DailyLimitHandler(
                accountId -> BigDecimal.ZERO,
                accountId -> new BigDecimal("-5000.00"));
        assertThrows(InvalidFraudProviderDataException.class,
                () -> negativeLimitHandler.check(validRequest));

        DailyLimitHandler invalidPrecisionLimitHandler = new DailyLimitHandler(
                accountId -> BigDecimal.ZERO,
                accountId -> new BigDecimal("5000.999"));
        assertThrows(InvalidFraudProviderDataException.class,
                () -> invalidPrecisionLimitHandler.check(validRequest));

        DailyLimitHandler sqlFailureHandler = new DailyLimitHandler(
                accountId -> {
                    throw new IllegalStateException("SELECT SUM(amount) FROM payments failed");
                },
                accountId -> new BigDecimal("5000.00"));
        InvalidFraudProviderDataException ex = assertThrows(
                InvalidFraudProviderDataException.class,
                () -> sqlFailureHandler.check(validRequest));
        assertFalse(ex.getMessage().contains("SELECT"));
        assertThrows(InvalidFraudCheckRequestException.class,
                () -> sqlFailureHandler.check(null));
    }
}
