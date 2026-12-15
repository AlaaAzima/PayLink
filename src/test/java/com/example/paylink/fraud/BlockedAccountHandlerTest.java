package com.example.paylink.fraud;

import com.example.paylink.fraud.chain.BlockedAccountHandler;
import com.example.paylink.fraud.chain.FraudCheckHandler;
import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import com.example.paylink.fraud.exception.InvalidFraudCheckRequestException;
import com.example.paylink.fraud.exception.InvalidFraudProviderDataException;
import com.example.paylink.fraud.provider.AccountStatusProvider;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class BlockedAccountHandlerTest {

    @Test
    void shouldRejectBlockedAccount() {

        AccountStatusProvider provider = accountId -> true;

        BlockedAccountHandler handler =
                new BlockedAccountHandler(provider);

        FraudCheckRequest request =
                new FraudCheckRequest("ACC-1", new BigDecimal("100"));

        FraudCheckResult result = handler.check(request);

        assertFalse(result.allowed());
        assertEquals("Account is blocked", result.reason());
    }

    @Test
    void shouldAllowUnblockedAccountWhenNoNextHandlerExists() {

        AccountStatusProvider provider = accountId -> false;

        BlockedAccountHandler handler =
                new BlockedAccountHandler(provider);

        FraudCheckRequest request =
                new FraudCheckRequest("ACC-1", new BigDecimal("100"));

        FraudCheckResult result = handler.check(request);

        assertTrue(result.allowed());
        assertEquals("Account is not blocked", result.reason());
    }

    @Test
    void shouldStopChainWhenAccountIsBlocked() {

        AccountStatusProvider provider = accountId -> true;

        BlockedAccountHandler handler =
                new BlockedAccountHandler(provider);

        boolean[] nextHandlerCalled = {false};

        FraudCheckHandler nextHandler = new FraudCheckHandler() {

            @Override
            public void setNext(FraudCheckHandler next) {
            }

            @Override
            public FraudCheckResult check(FraudCheckRequest request) {
                nextHandlerCalled[0] = true;
                return new FraudCheckResult(true, "Allowed");
            }
        };

        handler.setNext(nextHandler);

        FraudCheckRequest request =
                new FraudCheckRequest("ACC-1", new BigDecimal("100"));

        FraudCheckResult result = handler.check(request);

        assertFalse(result.allowed());
        assertFalse(nextHandlerCalled[0]);
    }

    @Test
    void shouldValidateRequestAndWrapUnexpectedProviderFailuresSafely() {
        BlockedAccountHandler handler = new BlockedAccountHandler(accountId -> false);
        assertThrows(InvalidFraudCheckRequestException.class, () -> handler.check(null));
        assertThrows(InvalidFraudCheckRequestException.class, () -> handler.check(
                new FraudCheckRequest(" ", new BigDecimal("100.00"))));
        assertThrows(InvalidFraudCheckRequestException.class, () -> handler.check(
                new FraudCheckRequest("ACC-1", new BigDecimal("100.123"))));

        BlockedAccountHandler failingHandler = new BlockedAccountHandler(accountId -> {
            throw new IllegalStateException(
                    "SELECT account_status FROM customers failed at SQL Server");
        });
        InvalidFraudProviderDataException ex = assertThrows(
                InvalidFraudProviderDataException.class,
                () -> failingHandler.check(
                        new FraudCheckRequest("ACC-1", new BigDecimal("100.00"))));
        assertFalse(ex.getMessage().contains("SELECT"));
        assertFalse(ex.getMessage().contains("SQL Server"));
    }
}
