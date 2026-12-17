package com.example.paylink.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.paylink.notification.channel.NotificationChannelSender;
import com.example.paylink.notification.channel.NotificationDeliveryResult;
import com.example.paylink.notification.channel.NotificationDispatchCommand;
import com.example.paylink.notification.channel.NotificationRecipientResolver;
import org.mockito.ArgumentCaptor;
import com.example.paylink.notification.config.NotificationProperties;
import com.example.paylink.notification.event.PaymentOutcomeEvent;
import com.example.paylink.notification.model.Notification;
import com.example.paylink.notification.model.NotificationChannel;
import com.example.paylink.notification.model.NotificationOutcomeType;
import com.example.paylink.notification.model.NotificationStatus;
import com.example.paylink.notification.repository.NotificationRepository;
import com.example.paylink.notification.service.NotificationServiceImpl;
import com.example.paylink.notification.template.DefaultNotificationTemplateRenderer;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class NotificationServiceImplTest {

    private NotificationRepository notificationRepository;
    private NotificationChannelSender smsSender;
    private NotificationChannelSender pushSender;
    private NotificationChannelSender emailSender;
    private NotificationProperties properties;
    private Instant currentTime;
    private Clock clock;
    private NotificationServiceImpl service;

    @BeforeEach
    void setUp() {
        notificationRepository = mock(NotificationRepository.class);
        smsSender = mock(NotificationChannelSender.class);
        pushSender = mock(NotificationChannelSender.class);
        emailSender = mock(NotificationChannelSender.class);

        when(smsSender.channel()).thenReturn(NotificationChannel.SMS);
        when(pushSender.channel()).thenReturn(NotificationChannel.PUSH);
        when(emailSender.channel()).thenReturn(NotificationChannel.EMAIL);

        properties = new NotificationProperties();
        currentTime = Instant.parse("2026-12-15T12:00:00Z");
        clock = new MutableClock(currentTime);

        NotificationRecipientResolver recipientResolver =
                (customerId, channel) -> Optional.of("mock-" + channel.name() + ":" + customerId);

        when(notificationRepository.saveAndFlush(any(Notification.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service = new NotificationServiceImpl(
                notificationRepository,
                new DefaultNotificationTemplateRenderer(properties),
                recipientResolver,
                List.of(smsSender, pushSender, emailSender),
                properties,
                clock);
    }

    @Test
    void shouldSendSmsAndPushByDefaultWithoutSendingEmail() {
        when(smsSender.send(any())).thenReturn(NotificationDeliveryResult.success("SMS-1"));
        when(pushSender.send(any())).thenReturn(NotificationDeliveryResult.success("PUSH-1"));

        service.handlePaymentOutcome(sampleCompletedEvent("pay-1"));

        ArgumentCaptor<NotificationDispatchCommand> smsCaptor =
                ArgumentCaptor.forClass(NotificationDispatchCommand.class);
        ArgumentCaptor<NotificationDispatchCommand> pushCaptor =
                ArgumentCaptor.forClass(NotificationDispatchCommand.class);
        verify(smsSender, times(1)).send(smsCaptor.capture());
        verify(pushSender, times(1)).send(pushCaptor.capture());
        verify(emailSender, never()).send(any());

        assertEquals(NotificationChannel.SMS, smsCaptor.getValue().channel());
        assertEquals("mock-SMS:cust-1", smsCaptor.getValue().recipient());
        assertEquals("REF-pay-1", smsCaptor.getValue().correlationReference());
        assertTrue(smsCaptor.getValue().body().contains("REF-pay-1"));
        assertTrue(smsCaptor.getValue().body().contains("352.50 EGP"));

        assertEquals(NotificationChannel.PUSH, pushCaptor.getValue().channel());
        assertEquals("Payment Successful", pushCaptor.getValue().subject());
        assertTrue(pushCaptor.getValue().body().contains("ElectroCo"));
    }

    @Test
    void shouldSendFailureDetailsToSmsAndPushWhenPaymentFails() {
        when(smsSender.send(any())).thenReturn(NotificationDeliveryResult.success("SMS-FAIL-1"));
        when(pushSender.send(any())).thenReturn(NotificationDeliveryResult.success("PUSH-FAIL-1"));

        PaymentOutcomeEvent failedEvent = new PaymentOutcomeEvent(
                "evt-fail-1",
                "pay-fail-1",
                "REF-FAIL-1",
                "cust-1",
                "AquaCo",
                new BigDecimal("180.00"),
                "EGP",
                NotificationOutcomeType.PAYMENT_FAILED,
                "Insufficient water balance",
                currentTime);

        service.handlePaymentOutcome(failedEvent);

        ArgumentCaptor<NotificationDispatchCommand> smsCaptor =
                ArgumentCaptor.forClass(NotificationDispatchCommand.class);
        ArgumentCaptor<NotificationDispatchCommand> pushCaptor =
                ArgumentCaptor.forClass(NotificationDispatchCommand.class);
        verify(smsSender, times(1)).send(smsCaptor.capture());
        verify(pushSender, times(1)).send(pushCaptor.capture());
        verify(emailSender, never()).send(any());

        assertTrue(smsCaptor.getValue().body().contains("REF-FAIL-1"));
        assertTrue(smsCaptor.getValue().body().contains("Insufficient water balance"));
        assertEquals("Payment Failed", pushCaptor.getValue().subject());
        assertTrue(pushCaptor.getValue().body().contains("AquaCo"));
    }

    @Test
    void shouldRejectNullEventSafely() {
        assertThrows(NullPointerException.class, () -> service.handlePaymentOutcome(null));
    }

    @Test
    void shouldReturnNotificationsByCustomerIdAndRejectBlankInput() {
        Notification pending = Notification.createPending(
                "evt-cust-1",
                "pay-cust-1",
                "PAY-CUST-1",
                "cust-1",
                NotificationOutcomeType.PAYMENT_COMPLETED,
                NotificationChannel.SMS,
                "mock-SMS:cust-1",
                null,
                "Body",
                currentTime);
        when(notificationRepository.findByCustomerIdOrderByCreatedAtDesc("cust-1"))
                .thenReturn(List.of(pending));

        List<com.example.paylink.notification.dto.NotificationResponse> responses =
                service.getNotificationsByCustomerId(" cust-1 ");

        assertEquals(1, responses.size());
        assertEquals("cust-1", responses.get(0).customerId());
        assertEquals("pay-cust-1", responses.get(0).paymentId());
        assertEquals(NotificationChannel.SMS, responses.get(0).channel());

        assertThrows(IllegalArgumentException.class,
                () -> service.getNotificationsByCustomerId(" "));
        assertThrows(IllegalArgumentException.class,
                () -> service.getNotificationsByCustomerId(null));
        assertThrows(IllegalArgumentException.class,
                () -> service.getNotificationsByPaymentId("   "));
    }

    @Test
    void shouldAlsoSendEmailWhenExplicitlyEnabled() {
        properties.getChannels().setEmailEnabled(true);
        when(smsSender.send(any())).thenReturn(NotificationDeliveryResult.success("SMS-1"));
        when(pushSender.send(any())).thenReturn(NotificationDeliveryResult.success("PUSH-1"));
        when(emailSender.send(any())).thenReturn(NotificationDeliveryResult.success("EMAIL-1"));

        service.handlePaymentOutcome(sampleCompletedEvent("pay-2"));

        verify(smsSender, times(1)).send(any());
        verify(pushSender, times(1)).send(any());
        verify(emailSender, times(1)).send(any());
    }

    @Test
    void shouldIsolateChannelFailuresSoPushStillSucceedsWhenSmsThrows() {
        Notification[] savedNotifications = new Notification[2];
        int[] index = {0};
        when(notificationRepository.saveAndFlush(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            if (n.getChannel() == NotificationChannel.SMS) {
                savedNotifications[0] = n;
            } else {
                savedNotifications[1] = n;
            }
            index[0]++;
            return n;
        });
        when(smsSender.send(any())).thenThrow(new RuntimeException("SMS gateway connection reset"));
        when(pushSender.send(any())).thenReturn(NotificationDeliveryResult.success("PUSH-2"));

        service.handlePaymentOutcome(sampleCompletedEvent("pay-3"));

        verify(smsSender, times(1)).send(any());
        verify(pushSender, times(1)).send(any());
        verify(notificationRepository, times(4)).saveAndFlush(any(Notification.class));

        assertEquals(NotificationStatus.FAILED, savedNotifications[0].getStatus());
        assertEquals(1, savedNotifications[0].getDeliveryAttempts());
        assertEquals(0, savedNotifications[0].getRetryCount());
        assertFalse(savedNotifications[0].getLastError().contains("connection reset"));
        assertEquals(NotificationStatus.SENT, savedNotifications[1].getStatus());
    }

    @Test
    void shouldNeverRetryInitiallySentNotifications() {
        when(smsSender.send(any())).thenReturn(NotificationDeliveryResult.success("SMS-OK"));
        when(pushSender.send(any())).thenReturn(NotificationDeliveryResult.success("PUSH-OK"));

        service.handlePaymentOutcome(sampleCompletedEvent("pay-sent"));

        when(notificationRepository.findByStatusAndNextRetryAtLessThanEqualOrderByCreatedAtAsc(
                any(), any())).thenReturn(List.of());

        ((MutableClock) clock).advance(Duration.ofMinutes(5));
        service.retryFailedNotifications();

        verify(smsSender, times(1)).send(any());
        verify(pushSender, times(1)).send(any());
    }

    @Test
    void shouldPreventDuplicateNotificationsOnRepeatedOrConcurrentEvent() {
        Notification existingSms = Notification.createPending(
                "evt-1", "pay-dup", "PAY-DUP", "cust-1",
                NotificationOutcomeType.PAYMENT_COMPLETED, NotificationChannel.SMS,
                "mock-SMS:cust-1", null, "msg", currentTime);
        when(notificationRepository.findByPaymentIdAndChannelAndOutcome(
                "pay-dup", NotificationChannel.SMS, NotificationOutcomeType.PAYMENT_COMPLETED))
                .thenReturn(Optional.of(existingSms));

        when(notificationRepository.findByPaymentIdAndChannelAndOutcome(
                "pay-dup", NotificationChannel.PUSH, NotificationOutcomeType.PAYMENT_COMPLETED))
                .thenReturn(Optional.empty());
        when(notificationRepository.saveAndFlush(any(Notification.class)))
                .thenThrow(new DataIntegrityViolationException("unique constraint"));

        service.handlePaymentOutcome(sampleCompletedEvent("pay-dup"));

        verify(smsSender, never()).send(any());
        verify(pushSender, never()).send(any());
    }

    @Test
    void shouldFollowInitialAttemptPlusThreeRetriesBeforeMarkingUndelivered() {
        properties.getChannels().setPushEnabled(false);
        Notification[] persisted = new Notification[1];
        when(notificationRepository.saveAndFlush(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            persisted[0] = n;
            return n;
        });
        when(smsSender.send(any()))
                .thenReturn(NotificationDeliveryResult.failure("Provider 503"));

        service.handlePaymentOutcome(sampleCompletedEvent("pay-retry"));

        Notification notification = persisted[0];
        assertEquals(NotificationStatus.FAILED, notification.getStatus());
        assertEquals(1, notification.getDeliveryAttempts());
        assertEquals(0, notification.getRetryCount());

        when(notificationRepository.findByStatusAndNextRetryAtLessThanEqualOrderByCreatedAtAsc(
                any(), any()))
                .thenAnswer(inv -> notification.getStatus() == NotificationStatus.FAILED
                        ? List.of(notification)
                        : List.of());

        // Retry 1 fails
        ((MutableClock) clock).advance(Duration.ofSeconds(30));
        service.retryFailedNotifications();
        assertEquals(NotificationStatus.FAILED, notification.getStatus());
        assertEquals(2, notification.getDeliveryAttempts());
        assertEquals(1, notification.getRetryCount());

        // Retry 2 fails (3rd total attempt -> still FAILED, NOT UNDELIVERED)
        ((MutableClock) clock).advance(Duration.ofSeconds(30));
        service.retryFailedNotifications();
        assertEquals(NotificationStatus.FAILED, notification.getStatus());
        assertEquals(3, notification.getDeliveryAttempts());
        assertEquals(2, notification.getRetryCount());

        // Retry 3 fails (4th total attempt -> UNDELIVERED)
        ((MutableClock) clock).advance(Duration.ofSeconds(30));
        service.retryFailedNotifications();
        assertEquals(NotificationStatus.UNDELIVERED, notification.getStatus());
        assertEquals(4, notification.getDeliveryAttempts());
        assertEquals(3, notification.getRetryCount());
        assertNull(notification.getNextRetryAt());

        verify(smsSender, times(4)).send(any());
    }

    @Test
    void shouldTransitionToSentOnSuccessfulRetryAndPreventFurtherRetries() {
        properties.getChannels().setPushEnabled(false);
        Notification[] persisted = new Notification[1];
        when(notificationRepository.saveAndFlush(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            persisted[0] = n;
            return n;
        });
        when(smsSender.send(any()))
                .thenReturn(NotificationDeliveryResult.failure("Temporary error"))
                .thenReturn(NotificationDeliveryResult.success("MOCK-SMS-RETRY-1"));

        service.handlePaymentOutcome(sampleCompletedEvent("pay-retry-ok"));

        Notification notification = persisted[0];
        assertEquals(NotificationStatus.FAILED, notification.getStatus());
        assertEquals(1, notification.getDeliveryAttempts());
        assertEquals(0, notification.getRetryCount());

        when(notificationRepository.findByStatusAndNextRetryAtLessThanEqualOrderByCreatedAtAsc(
                any(), any()))
                .thenAnswer(inv -> notification.getStatus() == NotificationStatus.FAILED
                        ? List.of(notification)
                        : List.of());

        ((MutableClock) clock).advance(Duration.ofSeconds(30));
        service.retryFailedNotifications();

        assertEquals(NotificationStatus.SENT, notification.getStatus());
        assertEquals(2, notification.getDeliveryAttempts());
        assertEquals(1, notification.getRetryCount());
        assertNull(notification.getNextRetryAt());
        assertEquals("MOCK-SMS-RETRY-1", notification.getMessageReference());

        ((MutableClock) clock).advance(Duration.ofSeconds(30));
        service.retryFailedNotifications();
        verify(smsSender, times(2)).send(any());
    }

    private PaymentOutcomeEvent sampleCompletedEvent(String paymentId) {
        return new PaymentOutcomeEvent(
                "evt-" + paymentId,
                paymentId,
                "REF-" + paymentId,
                "cust-1",
                "ElectroCo",
                new BigDecimal("352.50"),
                "EGP",
                NotificationOutcomeType.PAYMENT_COMPLETED,
                null,
                currentTime);
    }

    private static class MutableClock extends Clock {
        private Instant instant;

        MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            this.instant = this.instant.plus(duration);
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
