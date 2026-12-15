package com.example.paylink.notification.repository;

import com.example.paylink.notification.model.Notification;
import com.example.paylink.notification.model.NotificationChannel;
import com.example.paylink.notification.model.NotificationOutcomeType;
import com.example.paylink.notification.model.NotificationStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository for persisting and querying {@link Notification} records and retry queues.
 */
public interface NotificationRepository extends JpaRepository<Notification, String> {

    Optional<Notification> findByPaymentIdAndChannelAndOutcome(
            String paymentId,
            NotificationChannel channel,
            NotificationOutcomeType outcome);

    List<Notification> findByPaymentIdOrderByCreatedAtAsc(String paymentId);

    List<Notification> findByCustomerIdOrderByCreatedAtDesc(String customerId);

    List<Notification> findByStatusAndNextRetryAtLessThanEqualOrderByCreatedAtAsc(
            NotificationStatus status, Instant now);
}
