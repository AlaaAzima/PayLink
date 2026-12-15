package com.example.paylink.notification;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.example.paylink.notification.event.PaymentOutcomeEvent;
import com.example.paylink.notification.listener.PaymentOutcomeNotificationListener;
import com.example.paylink.notification.model.NotificationOutcomeType;
import com.example.paylink.notification.service.NotificationService;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class PaymentOutcomeEventAndListenerTest {

    @Test
    void shouldRejectIncompleteOrInvalidPaymentOutcomeEvents() {
        Instant now = Instant.now();
        BigDecimal amount = new BigDecimal("100.00");

        assertThrows(IllegalArgumentException.class, () -> new PaymentOutcomeEvent(
                " ", "pay-1", "REF-1", "cust-1", "ElectroCo", amount, "EGP",
                NotificationOutcomeType.PAYMENT_COMPLETED, null, now));
        assertThrows(IllegalArgumentException.class, () -> new PaymentOutcomeEvent(
                "evt-1", "", "REF-1", "cust-1", "ElectroCo", amount, "EGP",
                NotificationOutcomeType.PAYMENT_COMPLETED, null, now));
        assertThrows(IllegalArgumentException.class, () -> new PaymentOutcomeEvent(
                "evt-1", "pay-1", null, "cust-1", "ElectroCo", amount, "EGP",
                NotificationOutcomeType.PAYMENT_COMPLETED, null, now));
        assertThrows(IllegalArgumentException.class, () -> new PaymentOutcomeEvent(
                "evt-1", "pay-1", "REF-1", "   ", "ElectroCo", amount, "EGP",
                NotificationOutcomeType.PAYMENT_COMPLETED, null, now));
        assertThrows(IllegalArgumentException.class, () -> new PaymentOutcomeEvent(
                "evt-1", "pay-1", "REF-1", "cust-1", " ", amount, "EGP",
                NotificationOutcomeType.PAYMENT_COMPLETED, null, now));
        assertThrows(NullPointerException.class, () -> new PaymentOutcomeEvent(
                "evt-1", "pay-1", "REF-1", "cust-1", "ElectroCo", null, "EGP",
                NotificationOutcomeType.PAYMENT_COMPLETED, null, now));
        assertThrows(IllegalArgumentException.class, () -> new PaymentOutcomeEvent(
                "evt-1", "pay-1", "REF-1", "cust-1", "ElectroCo", amount, "",
                NotificationOutcomeType.PAYMENT_COMPLETED, null, now));
        assertThrows(NullPointerException.class, () -> new PaymentOutcomeEvent(
                "evt-1", "pay-1", "REF-1", "cust-1", "ElectroCo", amount, "EGP",
                null, null, now));
        assertThrows(NullPointerException.class, () -> new PaymentOutcomeEvent(
                "evt-1", "pay-1", "REF-1", "cust-1", "ElectroCo", amount, "EGP",
                NotificationOutcomeType.PAYMENT_COMPLETED, null, null));
    }

    @Test
    void listenerShouldIgnoreNullAndAbsorbServiceExceptionsSafely() {
        NotificationService notificationService = mock(NotificationService.class);
        PaymentOutcomeNotificationListener listener =
                new PaymentOutcomeNotificationListener(notificationService);

        assertDoesNotThrow(() -> listener.onPaymentOutcome(null));
        verify(notificationService, never()).handlePaymentOutcome(any());

        PaymentOutcomeEvent event = new PaymentOutcomeEvent(
                "evt-1", "pay-1", "REF-1", "cust-1", "ElectroCo",
                new BigDecimal("250.00"), "EGP",
                NotificationOutcomeType.PAYMENT_FAILED, "Timeout", Instant.now());
        doThrow(new RuntimeException("Simulated notification DB failure"))
                .when(notificationService).handlePaymentOutcome(event);

        assertDoesNotThrow(() -> listener.onPaymentOutcome(event));
    }
}
