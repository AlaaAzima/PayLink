package com.example.paylink.notification.service;

import com.example.paylink.notification.channel.NotificationChannelSender;
import com.example.paylink.notification.channel.NotificationDeliveryResult;
import com.example.paylink.notification.channel.NotificationDispatchCommand;
import com.example.paylink.notification.channel.NotificationRecipientResolver;
import com.example.paylink.notification.config.NotificationProperties;
import com.example.paylink.notification.dto.NotificationResponse;
import com.example.paylink.notification.event.PaymentOutcomeEvent;
import com.example.paylink.notification.model.Notification;
import com.example.paylink.notification.model.NotificationChannel;
import com.example.paylink.notification.model.NotificationStatus;
import com.example.paylink.notification.repository.NotificationRepository;
import com.example.paylink.notification.template.NotificationMessage;
import com.example.paylink.notification.template.NotificationTemplateRenderer;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default {@link NotificationService} coordinating deduplicated notification persistence, template
 * rendering, per-channel dispatch isolation, and FR-23 retry progression (1 initial attempt + up
 * to 3 retries before transitioning to {@link NotificationStatus#UNDELIVERED}).
 */
@Service
public class NotificationServiceImpl implements NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationServiceImpl.class);

    private final NotificationRepository notificationRepository;
    private final NotificationTemplateRenderer templateRenderer;
    private final NotificationRecipientResolver recipientResolver;
    private final Map<NotificationChannel, NotificationChannelSender> channelSenders;
    private final NotificationProperties properties;
    private final Clock clock;

    public NotificationServiceImpl(
            NotificationRepository notificationRepository,
            NotificationTemplateRenderer templateRenderer,
            NotificationRecipientResolver recipientResolver,
            List<NotificationChannelSender> senders,
            NotificationProperties properties,
            Clock clock) {
        this.notificationRepository = Objects.requireNonNull(
                notificationRepository, "NotificationRepository must not be null");
        this.templateRenderer = Objects.requireNonNull(
                templateRenderer, "NotificationTemplateRenderer must not be null");
        this.recipientResolver = Objects.requireNonNull(
                recipientResolver, "NotificationRecipientResolver must not be null");
        this.properties = Objects.requireNonNull(
                properties, "NotificationProperties must not be null");
        this.clock = Objects.requireNonNull(clock, "Clock must not be null");

        this.channelSenders = new EnumMap<>(NotificationChannel.class);
        if (senders != null) {
            for (NotificationChannelSender sender : senders) {
                if (sender != null && sender.channel() != null) {
                    this.channelSenders.putIfAbsent(sender.channel(), sender);
                }
            }
        }
    }

    @Override
    public void handlePaymentOutcome(PaymentOutcomeEvent event) {
        Objects.requireNonNull(event, "PaymentOutcomeEvent must not be null");

        List<NotificationChannel> targetChannels = resolveEnabledChannels();
        for (NotificationChannel channel : targetChannels) {
            try {
                dispatchForChannel(event, channel);
            } catch (RuntimeException ex) {
                // Keep per-channel isolation so one failing channel never blocks others.
                log.error("Unexpected failure dispatching {} notification for paymentId={}",
                        channel, event.paymentId(), ex);
            }
        }
    }

    @Override
    public void retryFailedNotifications() {
        Instant now = clock.instant();
        List<Notification> dueNotifications =
                notificationRepository.findByStatusAndNextRetryAtLessThanEqualOrderByCreatedAtAsc(
                        NotificationStatus.FAILED, now);

        for (Notification notification : dueNotifications) {
            if (notification.getStatus() != NotificationStatus.FAILED
                    || notification.isTerminal()) {
                continue;
            }
            try {
                attemptDelivery(notification);
            } catch (RuntimeException ex) {
                log.error("Unexpected error retrying notificationId={}",
                        notification.getNotificationId(), ex);
            }
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<NotificationResponse> getNotificationsByPaymentId(String paymentId) {
        if (paymentId == null || paymentId.isBlank()) {
            throw new IllegalArgumentException("Payment ID must not be blank");
        }
        return notificationRepository
                .findByPaymentIdOrderByCreatedAtAsc(paymentId.trim())
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<NotificationResponse> getNotificationsByCustomerId(String customerId) {
        if (customerId == null || customerId.isBlank()) {
            throw new IllegalArgumentException("Customer ID must not be blank");
        }
        return notificationRepository
                .findByCustomerIdOrderByCreatedAtDesc(customerId.trim())
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    private void dispatchForChannel(PaymentOutcomeEvent event, NotificationChannel channel) {
        if (notificationRepository
                .findByPaymentIdAndChannelAndOutcome(event.paymentId(), channel, event.outcome())
                .isPresent()) {
            log.debug("Skipping duplicate notification for paymentId={}, channel={}, outcome={}",
                    event.paymentId(), channel, event.outcome());
            return;
        }

        NotificationMessage rendered = templateRenderer.render(event, channel);
        String resolvedRecipient = recipientResolver
                .resolveRecipient(event.customerId(), channel)
                .filter(value -> !value.isBlank())
                .orElse("UNRESOLVED:" + channel.name());

        Notification pending = Notification.createPending(
                event.eventId(),
                event.paymentId(),
                event.paymentReference(),
                event.customerId(),
                event.outcome(),
                channel,
                resolvedRecipient,
                rendered.subject(),
                rendered.body(),
                clock.instant());

        Notification saved;
        try {
            saved = notificationRepository.saveAndFlush(pending);
        } catch (DataIntegrityViolationException ex) {
            log.debug("Concurrent duplicate notification prevented for "
                    + "paymentId={}, channel={}, outcome={}",
                    event.paymentId(), channel, event.outcome());
            return;
        }

        attemptDelivery(saved);
    }

    private void attemptDelivery(Notification notification) {
        Instant attemptedAt = clock.instant();
        NotificationProperties.Retry retryConfig = properties.getRetry();

        if (notification.getRecipient().startsWith("UNRESOLVED:")) {
            notification.recordFailure(
                    "No recipient contact available for channel " + notification.getChannel(),
                    retryConfig.getMaxRetries(),
                    retryConfig.getRetryDelay(),
                    attemptedAt);
            notificationRepository.saveAndFlush(notification);
            return;
        }

        NotificationChannelSender sender = channelSenders.get(notification.getChannel());
        if (sender == null) {
            notification.recordFailure(
                    "No channel sender configured for " + notification.getChannel(),
                    retryConfig.getMaxRetries(),
                    retryConfig.getRetryDelay(),
                    attemptedAt);
            notificationRepository.saveAndFlush(notification);
            return;
        }

        NotificationDispatchCommand command = new NotificationDispatchCommand(
                notification.getNotificationId(),
                notification.getRecipient(),
                notification.getChannel(),
                notification.getSubject(),
                notification.getMessageBody(),
                notification.getPaymentReference());

        try {
            NotificationDeliveryResult result = sender.send(command);
            if (result != null && result.delivered()) {
                notification.markSent(result.providerMessageId(), attemptedAt);
            } else {
                String reason = result != null ? result.failureReason() : "Empty provider result";
                notification.recordFailure(
                        reason,
                        retryConfig.getMaxRetries(),
                        retryConfig.getRetryDelay(),
                        attemptedAt);
            }
        } catch (RuntimeException ex) {
            log.warn("Notification delivery failed for notificationId={}, channel={}",
                    notification.getNotificationId(), notification.getChannel(), ex);
            notification.recordFailure(
                    "Provider delivery failed: " + ex.getClass().getSimpleName(),
                    retryConfig.getMaxRetries(),
                    retryConfig.getRetryDelay(),
                    attemptedAt);
        }

        notificationRepository.saveAndFlush(notification);
    }

    private List<NotificationChannel> resolveEnabledChannels() {
        NotificationProperties.Channels channels = properties.getChannels();
        List<NotificationChannel> enabled = new ArrayList<>();
        if (channels.isSmsEnabled()) {
            enabled.add(NotificationChannel.SMS);
        }
        if (channels.isPushEnabled()) {
            enabled.add(NotificationChannel.PUSH);
        }
        if (channels.isEmailEnabled()) {
            enabled.add(NotificationChannel.EMAIL);
        }
        return enabled;
    }

    private NotificationResponse mapToResponse(Notification notification) {
        return new NotificationResponse(
                notification.getNotificationId(),
                notification.getEventId(),
                notification.getPaymentId(),
                notification.getPaymentReference(),
                notification.getCustomerId(),
                notification.getOutcome(),
                notification.getChannel(),
                notification.getStatus(),
                notification.getDeliveryAttempts(),
                notification.getRetryCount(),
                notification.getMessageReference(),
                notification.getLastError(),
                notification.getCreatedAt(),
                notification.getUpdatedAt(),
                notification.getLastAttemptAt(),
                notification.getNextRetryAt(),
                notification.getSentAt());
    }
}
