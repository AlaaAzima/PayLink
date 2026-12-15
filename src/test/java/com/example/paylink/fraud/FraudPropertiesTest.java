package com.example.paylink.fraud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.paylink.fraud.chain.AmountLimitHandler;
import com.example.paylink.fraud.chain.VelocityLimitHandler;
import com.example.paylink.fraud.config.FraudModuleConfig;
import com.example.paylink.fraud.config.FraudProperties;
import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import com.example.paylink.fraud.provider.AccountLimitProvider;
import com.example.paylink.fraud.provider.AccountStatusProvider;
import com.example.paylink.fraud.provider.DailyPaymentProvider;
import com.example.paylink.fraud.provider.VelocityPaymentProvider;
import com.example.paylink.fraud.service.FraudCheckService;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class FraudPropertiesTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withBean("configurationPropertiesValidator", LocalValidatorFactoryBean.class)
            .withUserConfiguration(FraudModuleConfig.class);

    @Test
    void shouldLoadFraudPropertiesFromApplicationProperties() {
        contextRunner.run(context -> {
            assertTrue(context.isActive());
            FraudProperties properties = context.getBean(FraudProperties.class);
            assertEquals(new BigDecimal("5.00"), properties.getSingleLimit().getMinAmount());
            assertEquals(new BigDecimal("10000.00"), properties.getSingleLimit().getMaxAmount());
            assertEquals(5, properties.getVelocity().getMaxAttempts());
            assertEquals(Duration.ofSeconds(60), properties.getVelocity().getTimeWindow());
            assertEquals(Duration.ofMinutes(10), properties.getVelocity().getBlockDuration());

            AmountLimitHandler handler = context.getBean(AmountLimitHandler.class);
            assertTrue(handler.check(
                    new FraudCheckRequest("ACC-1", new BigDecimal("5.00"))).allowed());
            assertTrue(handler.check(
                    new FraudCheckRequest("ACC-1", new BigDecimal("10000.00"))).allowed());
            assertFalse(handler.check(
                    new FraudCheckRequest("ACC-1", new BigDecimal("4.99"))).allowed());
        });
    }

    @Test
    void shouldInjectOverriddenPropertiesIntoHandlersAndFraudCheckService() {
        contextRunner
                .withPropertyValues(
                        "paylink.fraud.single-limit.min-amount=10.00",
                        "paylink.fraud.single-limit.max-amount=500.00",
                        "paylink.fraud.velocity.max-attempts=3",
                        "paylink.fraud.velocity.time-window=30s",
                        "paylink.fraud.velocity.block-duration=5m")
                .withBean(AccountStatusProvider.class, () -> accountId -> false)
                .withBean(DailyPaymentProvider.class, () -> accountId -> BigDecimal.ZERO)
                .withBean(AccountLimitProvider.class, () -> accountId -> new BigDecimal("5000.00"))
                .withBean(VelocityPaymentProvider.class, () -> new VelocityPaymentProvider() {
                    @Override
                    public int getPaymentCountInLastMinute(String accountId) {
                        return 3;
                    }

                    @Override
                    public boolean isTemporarilyBlocked(String accountId) {
                        return false;
                    }

                    @Override
                    public void blockAccountForTenMinutes(String accountId) {
                    }
                })
                .run(context -> {
                    FraudCheckService service = context.getBean(FraudCheckService.class);
                    VelocityLimitHandler velocityHandler =
                            context.getBean(VelocityLimitHandler.class);
                    assertNotNull(velocityHandler);

                    FraudCheckResult belowMin = service.checkFraud(
                            new FraudCheckRequest("ACC-1", new BigDecimal("9.99")));
                    assertFalse(belowMin.allowed());

                    FraudCheckResult velocityRejected = service.checkFraud(
                            new FraudCheckRequest("ACC-1", new BigDecimal("100.00")));
                    assertFalse(velocityRejected.allowed());
                    assertEquals(
                            "Too many payments in 30 seconds. Account blocked for 5 minutes",
                            velocityRejected.reason());
                });
    }

    @Test
    void shouldRejectInvalidFraudPropertiesConfiguration() {
        contextRunner
                .withPropertyValues(
                        "paylink.fraud.single-limit.min-amount=200.00",
                        "paylink.fraud.single-limit.max-amount=100.00")
                .run(context -> {
                    assertNotNull(context.getStartupFailure());
                    assertTrue(hasCause(context.getStartupFailure(), BindValidationException.class));
                });

        contextRunner
                .withPropertyValues("paylink.fraud.velocity.time-window=0s")
                .run(context -> {
                    assertNotNull(context.getStartupFailure());
                    assertTrue(hasCause(context.getStartupFailure(), BindValidationException.class));
                });
    }

    private boolean hasCause(Throwable throwable, Class<? extends Throwable> expectedType) {
        Throwable current = throwable;
        while (current != null) {
            if (expectedType.isInstance(current)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
