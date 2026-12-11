package com.example.paylink.fraud;

import com.example.paylink.fraud.chain.AmountLimitHandler;
import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class AmountLimitHandlerTest {

    private FraudCheckResult checkAmount(String amount) {
        AmountLimitHandler handler = new AmountLimitHandler();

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
}
