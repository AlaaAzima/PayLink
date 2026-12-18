package com.example.paylink.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.paylink.notification.config.NotificationModuleConfig;
import com.example.paylink.notification.config.NotificationProperties;
import com.example.paylink.notification.service.NotificationRetryScheduler;
import com.example.paylink.notification.service.NotificationService;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class NotificationPropertiesTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withBean("configurationPropertiesValidator", LocalValidatorFactoryBean.class)
            .withUserConfiguration(NotificationModuleConfig.class)
            .withPropertyValues("paylink.notifications.retry.scheduler-enabled=false");

    @Test
    void shouldLoadDefaultNotificationPropertiesFromApplicationProperties() {
        contextRunner.run(context -> {
            assertTrue(context.isActive());
            NotificationProperties props = context.getBean(NotificationProperties.class);
            assertEquals(3, props.getRetry().getMaxRetries());
            assertEquals(Duration.ofSeconds(30), props.getRetry().getRetryDelay());
            assertTrue(props.getChannels().isSmsEnabled());
            assertTrue(props.getChannels().isPushEnabled());
            assertFalse(props.getChannels().isEmailEnabled());
            assertEquals("mock", props.getProviders().getMode());
            assertEquals("PayLink", props.getProviders().getSmsSenderId());
            assertEquals("paylink-mobile", props.getProviders().getPushAppId());
            assertEquals("no-reply@paylink.local", props.getProviders().getEmailFromAddress());
        });
    }

    @Test
    void shouldRejectInvalidNotificationRetryConfiguration() {
        contextRunner
                .withPropertyValues("paylink.notifications.retry.retry-delay=0s")
                .run(context -> {
                    assertNotNull(context.getStartupFailure());
                    assertTrue(hasCause(context.getStartupFailure(), BindValidationException.class));
                });
    }

    @Test
    void shouldRegisterRetrySchedulerWhenEnabledByConfigurationAndInvokeRetries() {
        NotificationService mockService = Mockito.mock(NotificationService.class);

        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withBean("configurationPropertiesValidator", LocalValidatorFactoryBean.class)
                .withBean(NotificationService.class, () -> mockService)
                .withUserConfiguration(NotificationModuleConfig.class,
                        NotificationRetryScheduler.class)
                .withPropertyValues("paylink.notifications.retry.retry-poll-delay=10s")
                .run(context -> {
                    assertTrue(context.containsBean("notificationRetryScheduler"));
                    NotificationRetryScheduler scheduler =
                            context.getBean(NotificationRetryScheduler.class);
                    scheduler.pollAndRetry();
                    Mockito.verify(mockService, Mockito.atLeastOnce()).retryFailedNotifications();
                });

        contextRunner.run(context ->
                assertFalse(context.containsBean("notificationRetryScheduler")));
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
