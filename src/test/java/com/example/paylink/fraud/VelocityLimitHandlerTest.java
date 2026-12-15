package com.example.paylink.fraud;

import com.example.paylink.fraud.chain.VelocityLimitHandler;
import com.example.paylink.fraud.config.FraudProperties;
import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import com.example.paylink.fraud.exception.InvalidFraudCheckRequestException;
import com.example.paylink.fraud.exception.InvalidFraudProviderDataException;
import com.example.paylink.fraud.provider.VelocityPaymentProvider;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VelocityLimitHandlerTest {

    private final FraudProperties fraudProperties = new FraudProperties();

    @Test
    void shouldAllowFirstPayment() {

        FakeVelocityPaymentProvider provider =
                new FakeVelocityPaymentProvider(0, false);

        VelocityLimitHandler handler =
                new VelocityLimitHandler(provider, fraudProperties);

        FraudCheckResult result = handler.check(createRequest());

        assertTrue(result.allowed());
        assertFalse(provider.blockCalled);
    }

    @Test
    void shouldAllowFifthPaymentWithinOneMinute() {

        FakeVelocityPaymentProvider provider =
                new FakeVelocityPaymentProvider(4, false);

        VelocityLimitHandler handler =
                new VelocityLimitHandler(provider, fraudProperties);

        FraudCheckResult result = handler.check(createRequest());

        assertTrue(result.allowed());
        assertFalse(provider.blockCalled);
    }

    @Test
    void shouldBlockAccountWhenPaymentCountExceedsFive() {

        FakeVelocityPaymentProvider provider =
                new FakeVelocityPaymentProvider(5, false);

        VelocityLimitHandler handler =
                new VelocityLimitHandler(provider, fraudProperties);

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
                new VelocityLimitHandler(provider, fraudProperties);

        FraudCheckResult result = handler.check(createRequest());

        assertFalse(result.allowed());
        assertFalse(provider.blockCalled);
        assertEquals(
                "Account is temporarily blocked",
                result.reason()
        );
    }

    @Test
    void shouldUseConfiguredVelocityThresholds() {
        FraudProperties customProperties = new FraudProperties();
        customProperties.getVelocity().setMaxAttempts(3);
        customProperties.getVelocity().setTimeWindow(Duration.ofSeconds(45));
        customProperties.getVelocity().setBlockDuration(Duration.ofMinutes(15));

        FakeVelocityPaymentProvider provider =
                new FakeVelocityPaymentProvider(3, false);
        VelocityLimitHandler handler =
                new VelocityLimitHandler(provider, customProperties);

        FraudCheckResult result = handler.check(createRequest());

        assertFalse(result.allowed());
        assertTrue(provider.blockCalled);
        assertEquals(
                "Too many payments in 45 seconds. Account blocked for 15 minutes",
                result.reason()
        );
    }

    @Test
    void shouldRejectNegativeVelocityCountAndInvalidInputs() {
        FakeVelocityPaymentProvider negativeProvider =
                new FakeVelocityPaymentProvider(-1, false);
        VelocityLimitHandler handler =
                new VelocityLimitHandler(negativeProvider, fraudProperties);

        assertThrows(InvalidFraudProviderDataException.class,
                () -> handler.check(createRequest()));
        assertFalse(negativeProvider.blockCalled);

        assertThrows(InvalidFraudCheckRequestException.class, () -> handler.check(null));
        assertThrows(InvalidFraudCheckRequestException.class, () -> handler.check(
                new FraudCheckRequest(" ", new BigDecimal("100.00"))));
        assertThrows(InvalidFraudCheckRequestException.class, () -> handler.check(
                new FraudCheckRequest("ACC-1", BigDecimal.ZERO)));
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
