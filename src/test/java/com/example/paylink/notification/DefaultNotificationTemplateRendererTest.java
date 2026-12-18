package com.example.paylink.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.paylink.notification.config.NotificationProperties;
import com.example.paylink.notification.event.PaymentOutcomeEvent;
import com.example.paylink.notification.model.NotificationChannel;
import com.example.paylink.notification.model.NotificationOutcomeType;
import com.example.paylink.notification.template.DefaultNotificationTemplateRenderer;
import com.example.paylink.notification.template.NotificationMessage;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class DefaultNotificationTemplateRendererTest {

    private final DefaultNotificationTemplateRenderer renderer =
            new DefaultNotificationTemplateRenderer(new NotificationProperties());

    @Test
    void shouldRenderCompletedSmsAndPushMessagesWithPaymentDetails() {
        PaymentOutcomeEvent event = new PaymentOutcomeEvent(
                "evt-1",
                "pay-1",
                "PAY-2026-0001",
                "cust-1",
                "ElectroCo",
                new BigDecimal("352.5"),
                "egp",
                NotificationOutcomeType.PAYMENT_COMPLETED,
                null,
                Instant.now());

        NotificationMessage sms = renderer.render(event, NotificationChannel.SMS);
        assertEquals("payment-completed-sms", sms.templateKey());
        assertNull(sms.subject());
        assertTrue(sms.body().contains("PAY-2026-0001"));
        assertTrue(sms.body().contains("ElectroCo"));
        assertTrue(sms.body().contains("352.50 EGP"));

        NotificationMessage push = renderer.render(event, NotificationChannel.PUSH);
        assertEquals("payment-completed-push", push.templateKey());
        assertEquals("Payment Successful", push.subject());
        assertTrue(push.body().contains("PAY-2026-0001"));
    }

    @Test
    void shouldSafelyDefaultMissingFailureReasonInFailedNotificationTemplates() {
        PaymentOutcomeEvent event = new PaymentOutcomeEvent(
                "evt-2",
                "pay-2",
                "PAY-2026-0002",
                "cust-1",
                "AquaCo",
                new BigDecimal("120.00"),
                "EGP",
                NotificationOutcomeType.PAYMENT_FAILED,
                "   ",
                Instant.now());

        NotificationMessage email = renderer.render(event, NotificationChannel.EMAIL);
        assertEquals("payment-failed-email", email.templateKey());
        assertTrue(email.subject().contains("PAY-2026-0002"));
        assertTrue(email.body().contains("Payment could not be completed"));

        PaymentOutcomeEvent nullReasonEvent = new PaymentOutcomeEvent(
                "evt-3",
                "pay-3",
                "PAY-2026-0003",
                "cust-1",
                "TopUpNet",
                new BigDecimal("50.00"),
                "EGP",
                NotificationOutcomeType.PAYMENT_FAILED,
                null,
                Instant.now());
        NotificationMessage smsFailed = renderer.render(nullReasonEvent, NotificationChannel.SMS);
        assertTrue(smsFailed.body().contains("Payment could not be completed"));
        assertThrows(NullPointerException.class,
                () -> renderer.render(null, NotificationChannel.SMS));
        assertThrows(NullPointerException.class,
                () -> renderer.render(nullReasonEvent, null));
    }

    @Test
    void shouldRenderWithCustomConfiguredTemplatesAndDefaultFallbackValues() {
        NotificationProperties properties = new NotificationProperties();
        NotificationProperties.Templates templates = properties.getTemplates();
        templates.setSmsCompleted("SMS OK {paymentReference}|{billerName}|{totalAmount}|{currency}");
        templates.setSmsFailed("SMS FAIL {paymentReference}|{failureReason}");
        templates.setPushCompletedTitle("Custom Success {paymentReference}");
        templates.setPushCompletedBody("Push body {billerName} {totalAmount} {currency}");
        templates.setPushFailedTitle("Custom Fail {paymentReference}");
        templates.setPushFailedBody("Push fail {failureReason}");
        templates.setEmailCompletedSubject("Subject {paymentReference}");
        templates.setEmailCompletedBody("Email body {billerName} {totalAmount} {currency}");
        templates.setEmailFailedSubject("Fail Subject {paymentReference}");
        templates.setEmailFailedBody("Fail body {failureReason}");

        DefaultNotificationTemplateRenderer customRenderer =
                new DefaultNotificationTemplateRenderer(properties);

        PaymentOutcomeEvent missingValuesEvent = new PaymentOutcomeEvent(
                "evt-4",
                "pay-4",
                "PAY-4",
                "cust-4",
                "ElectroCo",
                new BigDecimal("10.00"),
                "egp",
                NotificationOutcomeType.PAYMENT_COMPLETED,
                null,
                Instant.now());

        NotificationMessage sms = customRenderer.render(missingValuesEvent, NotificationChannel.SMS);
        NotificationMessage push = customRenderer.render(missingValuesEvent, NotificationChannel.PUSH);
        NotificationMessage email = customRenderer.render(missingValuesEvent, NotificationChannel.EMAIL);

        assertEquals("SMS OK PAY-4|ElectroCo|10.00|EGP", sms.body());
        assertNull(sms.subject());
        assertEquals("Custom Success PAY-4", push.subject());
        assertTrue(push.body().contains("ElectroCo 10.00 EGP"));
        assertEquals("Subject PAY-4", email.subject());
        assertTrue(email.body().contains("ElectroCo 10.00 EGP"));
    }
}
