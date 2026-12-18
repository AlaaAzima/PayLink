package com.example.paylink.notification.channel;

import com.example.paylink.notification.model.NotificationChannel;
import java.util.Optional;

/**
 * Port for resolving a customer's destination address (phone number, device token, or email)
 * for a given notification channel without coupling orchestration to account storage internals.
 */
public interface NotificationRecipientResolver {

    Optional<String> resolveRecipient(String customerId, NotificationChannel channel);
}
