package com.example.paylink.fraud;

import com.example.paylink.fraud.chain.VelocityLimitHandler;
import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import com.example.paylink.fraud.provider.VelocityPaymentProvider;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class VelocityLimitHandlerTest {

    @Test
    void shouldAllowFirstPayment() {

        FakeVelocityPaymentProvider provider =
                new FakeVelocityPaymentProvider(0, false);

        VelocityLimitHandler handler =
                new VelocityLimitHandler(provider);

        FraudCheckResult result = handler.check(createRequest());

        assertTrue(result.allowed());
        assertFalse(provider.blockCalled);
    }

    @Test
    void shouldAllowFifthPaymentWithinOneMinute() {

        FakeVelocityPaymentProvider provider =
                new FakeVelocityPaymentProvider(4, false);

        VelocityLimitHandler handler =
                new VelocityLimitHandler(provider);

        FraudCheckResult result = handler.check(createRequest());

        assertTrue(result.allowed());
        assertFalse(provider.blockCalled);
    }

    @Test
    void shouldBlockAccountWhenPaymentCountExceedsFive() {

        FakeVelocityPaymentProvider provider =
                new FakeVelocityPaymentProvider(5, false);

        VelocityLimitHandler handler =
                new VelocityLimitHandler(provider);

        FraudCheckResult result = handler.check(createRequest());

        assertFalse(result.allowed());
        assertTrue(provider.blockCalled);
        assertEquals(
                "Too many payments in 60 seconds. Account blocked for 10 minutes",
                result.reason()
        );
    }

    @Test
    void shouldRejectPaymentWhenAccountIsTemporarilyBlocked() {

        FakeVelocityPaymentProvider provider =
                new FakeVelocityPaymentProvider(2, true);

        VelocityLimitHandler handler =
                new VelocityLimitHandler(provider);

        FraudCheckResult result = handler.check(createRequest());

        assertFalse(result.allowed());
        assertFalse(provider.blockCalled);
        assertEquals(
                "Account is temporarily blocked",
                result.reason()
        );
    }

    private FraudCheckRequest createRequest() {
        return new FraudCheckRequest(
                "ACC-1",
                new BigDecimal("100")
        );
    }

    private static class FakeVelocityPaymentProvider
            implements VelocityPaymentProvider {

        private final int paymentCount;
        private boolean temporarilyBlocked;
        private boolean blockCalled;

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
            blockCalled = true;
            temporarilyBlocked = true;
        }
    }
}
