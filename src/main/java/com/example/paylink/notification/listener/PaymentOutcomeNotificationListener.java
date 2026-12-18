package com.example.paylink.notification.listener;

import com.example.paylink.notification.event.PaymentOutcomeEvent;
import com.example.paylink.notification.service.NotificationService;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Observer listening for committed definitive payment outcome events ({@code Completed} or
 * {@code Failed}) published by Payment Processing.
 *
 * <p>Integration contract for Payment Processing:
 * <ul>
 *   <li>Publish {@link PaymentOutcomeEvent} via Spring's {@code ApplicationEventPublisher}
 *       <strong>inside an active Payment Processing transaction</strong> when transitioning a
 *       payment to a definitive {@code Completed} or {@code Failed} outcome. Events published
 *       outside a transaction will not be processed ({@code fallbackExecution = false}).</li>
 *   <li>Never publish notifications for {@code Unknown} payments (per Team Decision Q6).</li>
 *   <li>Because this listener runs asynchronously on {@link TransactionPhase#AFTER_COMMIT},
 *       notification delivery failures cannot roll back committed payment or wallet state (Hard
 *       Case #5).</li>
 *   <li>Limitation documented in ADR-001: in-memory Spring events dispatched between transaction
 *       commit and persistence of the initial notification record have an in-memory crash window
 *       until a Transactional Outbox or external message broker is introduced.</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(
        prefix = "paylink.messaging.broker",
        name = "enabled",
        havingValue = "false")
public class PaymentOutcomeNotificationListener {

    private static final Logger log =
            LoggerFactory.getLogger(PaymentOutcomeNotificationListener.class);

    private final NotificationService notificationService;

    public PaymentOutcomeNotificationListener(NotificationService notificationService) {
        this.notificationService = Objects.requireNonNull(
                notificationService, "NotificationService must not be null");
    }

    @Async("notificationTaskExecutor")
    @TransactionalEventListener(
            phase = TransactionPhase.AFTER_COMMIT,
            fallbackExecution = false)
    public void onPaymentOutcome(PaymentOutcomeEvent event) {
        if (event == null) {
            return;
        }
        try {
            notificationService.handlePaymentOutcome(event);
        } catch (RuntimeException ex) {
            log.error("Failed to process PaymentOutcomeEvent for paymentId={}",
                    event.paymentId(), ex);
        }
    }
}
