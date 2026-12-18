package com.example.paylink.fraud;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.paylink.fraud.chain.AmountLimitHandler;
import com.example.paylink.fraud.config.FraudProperties;
import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import com.example.paylink.fraud.exception.InvalidFraudCheckRequestException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class AmountLimitHandlerTest {

    private final AmountLimitHandler handler = new AmountLimitHandler(new FraudProperties());

    private FraudCheckResult checkAmount(String amount) {
        FraudCheckRequest request =
                new FraudCheckRequest("ACC-1", new BigDecimal(amount));

        return handler.check(request);
    }

    @Test
    void shouldRejectAmountBelowMinimum() {
        assertFalse(checkAmount("4.00").allowed());
    }

    @Test
    void shouldRejectAmountJustBelowMinimum() {
        assertFalse(checkAmount("4.99").allowed());
    }

    @Test
    void shouldAllowMinimumAmount() {
        assertTrue(checkAmount("5.00").allowed());
    }

    @Test
    void shouldAllowAmountJustAboveMinimum() {
        assertTrue(checkAmount("5.01").allowed());
    }

    @Test
    void shouldAllowAmountJustBelowMaximum() {
        assertTrue(checkAmount("9999.99").allowed());
    }

    @Test
    void shouldAllowMaximumAmount() {
        assertTrue(checkAmount("10000.00").allowed());
    }

    @Test
    void shouldRejectAmountJustAboveMaximum() {
        assertFalse(checkAmount("10000.01").allowed());
    }

    @Test
    void shouldRejectAmountAboveMaximum() {
        assertFalse(checkAmount("10001.00").allowed());
    }

    @Test
    void shouldUseConfiguredLimitsWhenCustomized() {
        FraudProperties customProperties = new FraudProperties();
        customProperties.getSingleLimit().setMinAmount(new BigDecimal("20.00"));
        customProperties.getSingleLimit().setMaxAmount(new BigDecimal("500.00"));
        AmountLimitHandler customHandler = new AmountLimitHandler(customProperties);

        assertFalse(customHandler.check(
                new FraudCheckRequest("ACC-1", new BigDecimal("19.99"))).allowed());
        assertTrue(customHandler.check(
                new FraudCheckRequest("ACC-1", new BigDecimal("20.00"))).allowed());
        assertTrue(customHandler.check(
                new FraudCheckRequest("ACC-1", new BigDecimal("500.00"))).allowed());
        assertFalse(customHandler.check(
                new FraudCheckRequest("ACC-1", new BigDecimal("500.01"))).allowed());
    }

    @Test
    void shouldRejectInvalidRequestInputsAndMonetaryPrecision() {
        assertThrows(InvalidFraudCheckRequestException.class, () -> handler.check(null));
        assertThrows(InvalidFraudCheckRequestException.class, () -> handler.check(
                new FraudCheckRequest(null, new BigDecimal("10.00"))));
        assertThrows(InvalidFraudCheckRequestException.class, () -> handler.check(
                new FraudCheckRequest("", new BigDecimal("10.00"))));
        assertThrows(InvalidFraudCheckRequestException.class, () -> handler.check(
                new FraudCheckRequest("   ", new BigDecimal("10.00"))));
        assertThrows(InvalidFraudCheckRequestException.class, () -> handler.check(
                new FraudCheckRequest("ACC-1", null)));
        assertThrows(InvalidFraudCheckRequestException.class, () -> handler.check(
                new FraudCheckRequest("ACC-1", BigDecimal.ZERO)));
        assertThrows(InvalidFraudCheckRequestException.class, () -> handler.check(
                new FraudCheckRequest("ACC-1", new BigDecimal("-5.00"))));
        assertThrows(InvalidFraudCheckRequestException.class, () -> handler.check(
                new FraudCheckRequest("ACC-1", new BigDecimal("10.123"))));
        assertThrows(InvalidFraudCheckRequestException.class, () -> handler.check(
                new FraudCheckRequest("ACC-1", new BigDecimal("5.001"))));
    }
}
