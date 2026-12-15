package com.example.paylink.notification.channel;

import com.example.paylink.AccountsAndWallet.exception.AccountNotFoundException;
import com.example.paylink.AccountsAndWallet.service.CustomerAccountService;
import com.example.paylink.notification.model.NotificationChannel;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Mock recipient resolver bridging Notifications and {@link CustomerAccountService} without
 * assuming {@code Customer.identifier} is a real phone number or email address.
 *
 * <p>Missing cross-module integration: {@code Customer} currently stores only a generic
 * {@code identifier} and has no phone number, email address, or push device token fields. Real
 * channel adapters require a customer contact directory or extended {@code CustomerResponse}.
 */
@Component
public class MockNotificationRecipientResolver implements NotificationRecipientResolver {

    private static final Logger log =
            LoggerFactory.getLogger(MockNotificationRecipientResolver.class);

    private final ObjectProvider<CustomerAccountService> customerAccountServiceProvider;

    public MockNotificationRecipientResolver(
            ObjectProvider<CustomerAccountService> customerAccountServiceProvider) {
        this.customerAccountServiceProvider = Objects.requireNonNull(
                customerAccountServiceProvider,
                "CustomerAccountService ObjectProvider must not be null");
    }

    @Override
    public Optional<String> resolveRecipient(String customerId, NotificationChannel channel) {
        if (customerId == null || customerId.isBlank() || channel == null) {
            return Optional.empty();
        }
        String normalizedCustomerId = customerId.trim();
        CustomerAccountService accountService = customerAccountServiceProvider.getIfAvailable();
        if (accountService != null) {
            try {
                accountService.getCustomerById(normalizedCustomerId);
            } catch (AccountNotFoundException ex) {
                log.debug("Customer {} not found in Accounts module; "
                        + "using mock notification destination", normalizedCustomerId);
            }
        }
        String channelPrefix = "mock-" + channel.name().toLowerCase(Locale.ROOT);
        return Optional.of(channelPrefix + ":" + normalizedCustomerId);
    }
}
