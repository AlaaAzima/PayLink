package com.example.paylink.fraud;

import com.example.paylink.fraud.chain.AmountLimitHandler;
import com.example.paylink.fraud.chain.BlockedAccountHandler;
import com.example.paylink.fraud.chain.DailyLimitHandler;
import com.example.paylink.fraud.chain.VelocityLimitHandler;
import com.example.paylink.fraud.config.FraudProperties;
import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import com.example.paylink.fraud.exception.InvalidFraudCheckRequestException;
import com.example.paylink.fraud.exception.InvalidFraudProviderDataException;
import com.example.paylink.fraud.provider.AccountLimitProvider;
import com.example.paylink.fraud.provider.AccountStatusProvider;
import com.example.paylink.fraud.provider.DailyPaymentProvider;
import com.example.paylink.fraud.provider.VelocityPaymentProvider;
import com.example.paylink.fraud.service.FraudCheckService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class FraudCheckServiceTest {

    @Test
    void shouldAllowPaymentWhenAllChecksPass() {

        FraudCheckService service = createService(
                false,
                "2000",
                "5000",
                2,
                false
        );

        FraudCheckRequest request =
                new FraudCheckRequest("ACC-1", new BigDecimal("1000"));

        FraudCheckResult result = service.checkFraud(request);

        assertTrue(result.allowed());
    }

    @Test
    void shouldRejectBlockedAccount() {

        FraudCheckService service = createService(
                true,
                "2000",
                "5000",
                2,
                false
        );

        FraudCheckRequest request =
                new FraudCheckRequest("ACC-1", new BigDecimal("100"));

        FraudCheckResult result = service.checkFraud(request);

        assertFalse(result.allowed());
        assertEquals("Account is blocked", result.reason());
    }

    @Test
    void shouldRejectAmountAboveMaximumLimit() {

        FraudCheckService service = createService(
                false,
                "2000",
                "5000",
                2,
                false
        );

        FraudCheckRequest request =
                new FraudCheckRequest("ACC-1", new BigDecimal("10001"));

        FraudCheckResult result = service.checkFraud(request);

        assertFalse(result.allowed());
    }

    @Test
    void shouldRejectPaymentWhenDailyLimitIsExceeded() {

        FraudCheckService service = createService(
                false,
                "4500",
                "5000",
                2,
                false
        );

        FraudCheckRequest request =
                new FraudCheckRequest("ACC-1", new BigDecimal("1000"));

        FraudCheckResult result = service.checkFraud(request);

        assertFalse(result.allowed());
        assertEquals(
                "Daily payment limit exceeded",
                result.reason()
        );
    }

    @Test
    void shouldRejectPaymentWhenVelocityLimitIsExceeded() {

        FraudCheckService service = createService(
                false,
                "2000",
                "5000",
                5,
                false
        );

        FraudCheckRequest request =
                new FraudCheckRequest("ACC-1", new BigDecimal("100"));

        FraudCheckResult result = service.checkFraud(request);

        assertFalse(result.allowed());
        assertEquals(
                "Too many payments in 60 seconds. Account blocked for 10 minutes",
                result.reason()
        );
    }

    @Test
    void shouldRejectInvalidRequestInputsBeforeInvokingProviders() {
        AccountStatusProvider failingStatusProvider = accountId -> {
            throw new AssertionError("Provider should not be called for invalid request");
        };
        FraudCheckService service = new FraudCheckService(
                new BlockedAccountHandler(failingStatusProvider),
                new AmountLimitHandler(new FraudProperties()),
                new DailyLimitHandler(
                        accountId -> BigDecimal.ZERO,
                        accountId -> new BigDecimal("5000.00")),
                new VelocityLimitHandler(
                        new FakeVelocityPaymentProvider(0, false),
                        new FraudProperties()));

        assertThrows(InvalidFraudCheckRequestException.class, () -> service.checkFraud(null));
        assertThrows(InvalidFraudCheckRequestException.class, () -> service.checkFraud(
                new FraudCheckRequest(null, new BigDecimal("100.00"))));
        assertThrows(InvalidFraudCheckRequestException.class, () -> service.checkFraud(
                new FraudCheckRequest("   ", new BigDecimal("100.00"))));
        assertThrows(InvalidFraudCheckRequestException.class, () -> service.checkFraud(
                new FraudCheckRequest("ACC-1", null)));
        assertThrows(InvalidFraudCheckRequestException.class, () -> service.checkFraud(
                new FraudCheckRequest("ACC-1", BigDecimal.ZERO)));
        assertThrows(InvalidFraudCheckRequestException.class, () -> service.checkFraud(
                new FraudCheckRequest("ACC-1", new BigDecimal("-10.00"))));
        assertThrows(InvalidFraudCheckRequestException.class, () -> service.checkFraud(
                new FraudCheckRequest("ACC-1", new BigDecimal("100.123"))));
    }

    @Test
    void shouldRejectInvalidProviderResponsesAcrossChainWithoutLeakingInternals() {
        FraudCheckService service = new FraudCheckService(
                new BlockedAccountHandler(accountId -> false),
                new AmountLimitHandler(new FraudProperties()),
                new DailyLimitHandler(
                        accountId -> null,
                        accountId -> new BigDecimal("5000.00")),
                new VelocityLimitHandler(
                        new FakeVelocityPaymentProvider(0, false),
                        new FraudProperties()));

        InvalidFraudProviderDataException ex = assertThrows(
                InvalidFraudProviderDataException.class,
                () -> service.checkFraud(
                        new FraudCheckRequest("ACC-1", new BigDecimal("100.00"))));
        assertFalse(ex.getMessage().contains("ACC-1"));
    }

    private FraudCheckService createService(
            boolean blocked,
            String todayTotal,
            String dailyLimit,
            int paymentCount,
            boolean temporarilyBlocked) {

        FraudProperties fraudProperties = new FraudProperties();

        AccountStatusProvider accountStatusProvider =
                accountId -> blocked;

        DailyPaymentProvider dailyPaymentProvider =
                accountId -> new BigDecimal(todayTotal);

        AccountLimitProvider accountLimitProvider =
                accountId -> new BigDecimal(dailyLimit);

        VelocityPaymentProvider velocityPaymentProvider =
                new FakeVelocityPaymentProvider(
                        paymentCount,
                        temporarilyBlocked
                );

        BlockedAccountHandler blockedHandler =
                new BlockedAccountHandler(accountStatusProvider);

        AmountLimitHandler amountHandler =
                new AmountLimitHandler(fraudProperties);

        DailyLimitHandler dailyHandler =
                new DailyLimitHandler(
                        dailyPaymentProvider,
                        accountLimitProvider
                );

        VelocityLimitHandler velocityHandler =
                new VelocityLimitHandler(velocityPaymentProvider, fraudProperties);

        return new FraudCheckService(
                blockedHandler,
                amountHandler,
                dailyHandler,
                velocityHandler
        );
    }

    private static class FakeVelocityPaymentProvider
            implements VelocityPaymentProvider {

        private final int paymentCount;
        private final boolean temporarilyBlocked;

        FakeVelocityPaymentProvider(
                int paymentCount,
                boolean temporarilyBlocked) {

            this.paymentCount = paymentCount;
            this.temporarilyBlocked = temporarilyBlocked;
        }

        @Override
        public int getPaymentCountInLastMinute(String accountId) {
            return paymentCount;
        }

        @Override
        public boolean isTemporarilyBlocked(String accountId) {
            return temporarilyBlocked;
        }

        @Override
        public void blockAccountForTenMinutes(String accountId) {
        }
    }
}
