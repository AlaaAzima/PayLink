package com.example.paylink.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.paylink.notification.channel.NotificationChannelSender;
import com.example.paylink.notification.channel.NotificationDeliveryResult;
import com.example.paylink.notification.channel.NotificationDispatchCommand;
import com.example.paylink.notification.dto.NotificationResponse;
import com.example.paylink.notification.event.PaymentOutcomeEvent;
import com.example.paylink.notification.model.NotificationChannel;
import com.example.paylink.notification.model.NotificationOutcomeType;
import com.example.paylink.notification.model.NotificationStatus;
import com.example.paylink.notification.repository.NotificationRepository;
import com.example.paylink.notification.service.NotificationService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = {
    "paylink.notifications.retry.scheduler-enabled=false",
    "paylink.notifications.retry.retry-delay=30s",
    "paylink.notifications.providers.mode=test"
})
@ActiveProfiles("test")
class NotificationIntegrationTest {

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private TestClockControl testClockControl;

    @Autowired
    private ControllableSmsSender controllableSmsSender;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        testClockControl.reset(Instant.parse("2026-12-15T14:00:00Z"));
        controllableSmsSender.reset();
    }

    @Test
    void shouldPersistInitialAttemptPlusThreeRetriesAndThenMarkUndeliveredInDatabase() {
        controllableSmsSender.setFailRemainingAttempts(10);

        PaymentOutcomeEvent event = new PaymentOutcomeEvent(
                "evt-int-1",
                "pay-int-1",
                "PAY-INT-1",
                "cust-int-1",
                "ElectroCo",
                new BigDecimal("352.50"),
                "EGP",
                NotificationOutcomeType.PAYMENT_FAILED,
                "Biller refused",
                testClockControl.instant());

        notificationService.handlePaymentOutcome(event);

        List<NotificationResponse> afterInitial =
                notificationService.getNotificationsByPaymentId("pay-int-1");
        assertEquals(2, afterInitial.size());

        NotificationResponse smsAfterInitial = findByChannel(afterInitial, NotificationChannel.SMS);
        NotificationResponse pushAfterInitial =
                findByChannel(afterInitial, NotificationChannel.PUSH);
        assertEquals(NotificationStatus.FAILED, smsAfterInitial.status());
        assertEquals(1, smsAfterInitial.deliveryAttempts());
        assertEquals(0, smsAfterInitial.retryCount());
        assertEquals(NotificationStatus.SENT, pushAfterInitial.status());
        assertEquals(1, pushAfterInitial.deliveryAttempts());

        // Retry 1 (total attempts = 2, retryCount = 1)
        testClockControl.advance(Duration.ofSeconds(30));
        notificationService.retryFailedNotifications();
        NotificationResponse smsAfterRetry1 = findByChannel(
                notificationService.getNotificationsByPaymentId("pay-int-1"),
                NotificationChannel.SMS);
        assertEquals(NotificationStatus.FAILED, smsAfterRetry1.status());
        assertEquals(2, smsAfterRetry1.deliveryAttempts());
        assertEquals(1, smsAfterRetry1.retryCount());

        // Retry 2 (total attempts = 3, retryCount = 2 -> still FAILED)
        testClockControl.advance(Duration.ofSeconds(30));
        notificationService.retryFailedNotifications();
        NotificationResponse smsAfterRetry2 = findByChannel(
                notificationService.getNotificationsByPaymentId("pay-int-1"),
                NotificationChannel.SMS);
        assertEquals(NotificationStatus.FAILED, smsAfterRetry2.status());
        assertEquals(3, smsAfterRetry2.deliveryAttempts());
        assertEquals(2, smsAfterRetry2.retryCount());

        // Retry 3 (total attempts = 4, retryCount = 3 -> UNDELIVERED)
        testClockControl.advance(Duration.ofSeconds(30));
        notificationService.retryFailedNotifications();
        NotificationResponse smsAfterRetry3 = findByChannel(
                notificationService.getNotificationsByPaymentId("pay-int-1"),
                NotificationChannel.SMS);
        assertEquals(NotificationStatus.UNDELIVERED, smsAfterRetry3.status());
        assertEquals(4, smsAfterRetry3.deliveryAttempts());
        assertEquals(3, smsAfterRetry3.retryCount());
        assertNull(smsAfterRetry3.nextRetryAt());

        // Subsequent poll must not retry UNDELIVERED or SENT notifications
        testClockControl.advance(Duration.ofSeconds(60));
        notificationService.retryFailedNotifications();
        assertEquals(4, controllableSmsSender.getCallCount());
    }

    @Test
    void shouldOnlyRetryDueFailedNotificationsAndStopAfterSuccessfulRetry() {
        controllableSmsSender.setFailRemainingAttempts(2);

        PaymentOutcomeEvent event = new PaymentOutcomeEvent(
                "evt-int-2",
                "pay-int-2",
                "PAY-INT-2",
                "cust-int-2",
                "ElectroCo",
                new BigDecimal("210.00"),
                "EGP",
                NotificationOutcomeType.PAYMENT_COMPLETED,
                null,
                testClockControl.instant());

        notificationService.handlePaymentOutcome(event);
        assertEquals(1, controllableSmsSender.getCallCount());

        // Not due yet (only 10s elapsed vs 30s retryDelay): must NOT retry
        testClockControl.advance(Duration.ofSeconds(10));
        notificationService.retryFailedNotifications();
        assertEquals(1, controllableSmsSender.getCallCount());

        // Due at +30s total: Retry 1 fails -> deliveryAttempts=2, retryCount=1, still FAILED
        testClockControl.advance(Duration.ofSeconds(20));
        notificationService.retryFailedNotifications();
        assertEquals(2, controllableSmsSender.getCallCount());
        NotificationResponse smsAfterRetry1 = findByChannel(
                notificationService.getNotificationsByPaymentId("pay-int-2"),
                NotificationChannel.SMS);
        assertEquals(NotificationStatus.FAILED, smsAfterRetry1.status());
        assertEquals(2, smsAfterRetry1.deliveryAttempts());
        assertEquals(1, smsAfterRetry1.retryCount());

        // Due at next +30s: Retry 2 succeeds -> SENT, deliveryAttempts=3, retryCount=2
        testClockControl.advance(Duration.ofSeconds(30));
        notificationService.retryFailedNotifications();
        assertEquals(3, controllableSmsSender.getCallCount());
        NotificationResponse smsAfterRetry2 = findByChannel(
                notificationService.getNotificationsByPaymentId("pay-int-2"),
                NotificationChannel.SMS);
        assertEquals(NotificationStatus.SENT, smsAfterRetry2.status());
        assertEquals(3, smsAfterRetry2.deliveryAttempts());
        assertEquals(2, smsAfterRetry2.retryCount());
        assertNull(smsAfterRetry2.nextRetryAt());
        assertNotNull(smsAfterRetry2.sentAt());
        assertTrue(smsAfterRetry2.messageReference().startsWith("MOCK-CTRL-SMS-"));

        // Further retries must not re-send SENT notifications
        testClockControl.advance(Duration.ofSeconds(60));
        notificationService.retryFailedNotifications();
        assertEquals(3, controllableSmsSender.getCallCount());
    }

    @Test
    void shouldDispatchAfterCommitAndNotTriggerOnTransactionRollback() throws Exception {
        controllableSmsSender.setFailRemainingAttempts(1);

        // Publishing outside an active transaction must NOT trigger AFTER_COMMIT listener
        PaymentOutcomeEvent nonTxEvent = new PaymentOutcomeEvent(
                "evt-no-tx",
                "pay-no-tx",
                "PAY-NO-TX",
                "cust-int-2",
                "AquaCo",
                new BigDecimal("100.00"),
                "EGP",
                NotificationOutcomeType.PAYMENT_COMPLETED,
                null,
                testClockControl.instant());
        eventPublisher.publishEvent(nonTxEvent);
        Thread.sleep(150);
        assertEquals(0, notificationService.getNotificationsByPaymentId("pay-no-tx").size());

        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        PaymentOutcomeEvent rolledBackEvent = new PaymentOutcomeEvent(
                "evt-rb",
                "pay-rb",
                "PAY-RB",
                "cust-int-2",
                "AquaCo",
                new BigDecimal("100.00"),
                "EGP",
                NotificationOutcomeType.PAYMENT_COMPLETED,
                null,
                testClockControl.instant());

        txTemplate.executeWithoutResult(status -> {
            eventPublisher.publishEvent(rolledBackEvent);
            status.setRollbackOnly();
        });

        Thread.sleep(150);
        assertEquals(0, notificationService.getNotificationsByPaymentId("pay-rb").size());

        PaymentOutcomeEvent committedEvent = new PaymentOutcomeEvent(
                "evt-ok",
                "pay-ok",
                "PAY-OK",
                "cust-int-2",
                "AquaCo",
                new BigDecimal("100.00"),
                "EGP",
                NotificationOutcomeType.PAYMENT_COMPLETED,
                null,
                testClockControl.instant());

        txTemplate.executeWithoutResult(status -> eventPublisher.publishEvent(committedEvent));

        List<NotificationResponse> saved = awaitNotifications("pay-ok", 2);
        NotificationResponse sms = findByChannel(saved, NotificationChannel.SMS);
        NotificationResponse push = findByChannel(saved, NotificationChannel.PUSH);
        assertEquals(NotificationStatus.FAILED, sms.status());
        assertEquals(NotificationStatus.SENT, push.status());
        assertNotNull(push.messageReference());
    }

    @Test
    void shouldPersistAndDispatchFailedPaymentOutcomeThroughAfterCommitListener()
            throws Exception {
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        PaymentOutcomeEvent failedEvent = new PaymentOutcomeEvent(
                "evt-fail-tx",
                "pay-fail-tx",
                "PAY-FAIL-TX",
                "cust-int-3",
                "AquaCo",
                new BigDecimal("195.00"),
                "EGP",
                NotificationOutcomeType.PAYMENT_FAILED,
                "AquaCo refused transaction",
                testClockControl.instant());

        txTemplate.executeWithoutResult(status -> eventPublisher.publishEvent(failedEvent));

        List<NotificationResponse> saved = awaitNotifications("pay-fail-tx", 2);
        NotificationResponse sms = findByChannel(saved, NotificationChannel.SMS);
        NotificationResponse push = findByChannel(saved, NotificationChannel.PUSH);
        assertEquals(NotificationStatus.SENT, sms.status());
        assertEquals(NotificationStatus.SENT, push.status());
    }

    @Test
    void shouldPreventDuplicateNotificationsInDatabaseWhenSameEventHandledTwice() {
        PaymentOutcomeEvent event = new PaymentOutcomeEvent(
                "evt-dup-db",
                "pay-dup-db",
                "PAY-DUP-DB",
                "cust-int-4",
                "ElectroCo",
                new BigDecimal("99.00"),
                "EGP",
                NotificationOutcomeType.PAYMENT_COMPLETED,
                null,
                testClockControl.instant());

        notificationService.handlePaymentOutcome(event);
        notificationService.handlePaymentOutcome(event);

        List<NotificationResponse> saved =
                notificationService.getNotificationsByPaymentId("pay-dup-db");
        assertEquals(2, saved.size());
        assertEquals(1, controllableSmsSender.getCallCount());
    }

    @Test
    void shouldResumePersistedFailedNotificationsFromDatabaseAfterRestart() {
        controllableSmsSender.setFailRemainingAttempts(1);
        PaymentOutcomeEvent event = new PaymentOutcomeEvent(
                "evt-restart",
                "pay-restart",
                "PAY-RESTART",
                "cust-int-5",
                "ElectroCo",
                new BigDecimal("150.00"),
                "EGP",
                NotificationOutcomeType.PAYMENT_COMPLETED,
                null,
                testClockControl.instant());

        notificationService.handlePaymentOutcome(event);
        assertEquals(
                NotificationStatus.FAILED,
                findByChannel(
                        notificationService.getNotificationsByPaymentId("pay-restart"),
                        NotificationChannel.SMS).status());

        testClockControl.advance(Duration.ofSeconds(30));
        notificationService.retryFailedNotifications();

        NotificationResponse recoveredSms = findByChannel(
                notificationService.getNotificationsByPaymentId("pay-restart"),
                NotificationChannel.SMS);
        assertEquals(NotificationStatus.SENT, recoveredSms.status());
        assertEquals(2, recoveredSms.deliveryAttempts());
        assertEquals(1, recoveredSms.retryCount());
    }

    private List<NotificationResponse> awaitNotifications(String paymentId, int expectedCount)
            throws InterruptedException {
        for (int i = 0; i < 40; i++) {
            List<NotificationResponse> list =
                    notificationService.getNotificationsByPaymentId(paymentId);
            if (list.size() == expectedCount
                    && list.stream().allMatch(n -> n.deliveryAttempts() > 0)) {
                return list;
            }
            Thread.sleep(50);
        }
        return notificationService.getNotificationsByPaymentId(paymentId);
    }

    private NotificationResponse findByChannel(
            List<NotificationResponse> items, NotificationChannel channel) {
        return items.stream()
                .filter(item -> item.channel() == channel)
                .findFirst()
                .orElseThrow();
    }

    @TestConfiguration
    static class NotificationTestSupportConfig {

        @Bean
        @Primary
        TestClockControl testClockControl() {
            return new TestClockControl(Instant.parse("2026-12-15T14:00:00Z"));
        }

        @Bean
        @Primary
        ControllableSmsSender controllableSmsSender() {
            return new ControllableSmsSender();
        }

        @Bean
        NotificationChannelSender testPushSender() {
            return new NotificationChannelSender() {
                @Override
                public NotificationChannel channel() {
                    return NotificationChannel.PUSH;
                }

                @Override
                public NotificationDeliveryResult send(NotificationDispatchCommand command) {
                    return NotificationDeliveryResult.success(
                            "TEST-PUSH-" + command.notificationId());
                }
            };
        }
    }

    static class TestClockControl extends Clock {
        private Instant current;

        TestClockControl(Instant initial) {
            this.current = initial;
        }

        void reset(Instant value) {
            this.current = value;
        }

        void advance(Duration duration) {
            this.current = this.current.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }

    static class ControllableSmsSender implements NotificationChannelSender {

        private final AtomicInteger failRemaining = new AtomicInteger(0);
        private final AtomicInteger calls = new AtomicInteger(0);

        void reset() {
            failRemaining.set(0);
            calls.set(0);
        }

        void setFailRemainingAttempts(int count) {
            failRemaining.set(count);
        }

        int getCallCount() {
            return calls.get();
        }

        @Override
        public NotificationChannel channel() {
            return NotificationChannel.SMS;
        }

        @Override
        public NotificationDeliveryResult send(NotificationDispatchCommand command) {
            calls.incrementAndGet();
            if (failRemaining.getAndDecrement() > 0) {
                return NotificationDeliveryResult.failure("Simulated SMS outage");
            }
            return NotificationDeliveryResult.success("MOCK-CTRL-SMS-" + calls.get());
        }
    }
}
