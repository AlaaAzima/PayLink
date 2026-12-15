package com.example.paylink.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.model.AccountStatus;
import com.example.paylink.AccountsAndWallet.model.VerificationTier;
import com.example.paylink.AccountsAndWallet.service.CustomerAccountService;
import com.example.paylink.notification.channel.MockEmailNotificationSender;
import com.example.paylink.notification.channel.MockNotificationRecipientResolver;
import com.example.paylink.notification.channel.MockPushNotificationSender;
import com.example.paylink.notification.channel.MockSmsNotificationSender;
import com.example.paylink.notification.channel.NotificationDeliveryResult;
import com.example.paylink.notification.channel.NotificationDispatchCommand;
import com.example.paylink.notification.config.NotificationProperties;
import com.example.paylink.notification.model.NotificationChannel;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.ObjectProvider;

class MockNotificationProvidersTest {

    private final NotificationProperties properties = new NotificationProperties();

    @Test
    void mockChannelSendersShouldDeliverMatchingChannelAndRejectBlankRecipient() {
        MockSmsNotificationSender smsSender = new MockSmsNotificationSender(properties);
        MockPushNotificationSender pushSender = new MockPushNotificationSender(properties);
        MockEmailNotificationSender emailSender = new MockEmailNotificationSender(properties);

        NotificationDeliveryResult smsResult = smsSender.send(new NotificationDispatchCommand(
                "notif-1", "mock-sms:cust-1", NotificationChannel.SMS, null, "Hello", "PAY-1"));
        assertTrue(smsResult.delivered());
        assertNotNull(smsResult.providerMessageId());
        assertTrue(smsResult.providerMessageId().startsWith("MOCK-SMS-"));

        NotificationDeliveryResult pushResult = pushSender.send(new NotificationDispatchCommand(
                "notif-2", "mock-push:cust-1", NotificationChannel.PUSH, "Title", "Body", "PAY-1"));
        assertTrue(pushResult.delivered());
        assertTrue(pushResult.providerMessageId().startsWith("MOCK-PUSH-"));

        NotificationDeliveryResult emailResult = emailSender.send(new NotificationDispatchCommand(
                "notif-3", "mock-email:cust-1", NotificationChannel.EMAIL, "Subj", "Body", "PAY-1"));
        assertTrue(emailResult.delivered());
        assertTrue(emailResult.providerMessageId().startsWith("MOCK-EMAIL-"));

        NotificationDeliveryResult invalid = smsSender.send(new NotificationDispatchCommand(
                "notif-4", " ", NotificationChannel.SMS, null, "Body", "PAY-1"));
        assertFalse(invalid.delivered());
    }

    @Test
    @SuppressWarnings("unchecked")
    void mockRecipientResolverShouldNotAssumeIdentifierIsPhoneOrEmail() {
        CustomerAccountService accountService = Mockito.mock(CustomerAccountService.class);
        Mockito.when(accountService.getCustomerById("cust-1")).thenReturn(new CustomerResponse(
                "cust-1",
                "username-not-phone-or-email",
                AccountStatus.ACTIVE,
                null,
                null,
                VerificationTier.BASIC,
                new BigDecimal("5000.00"),
                "wal-1",
                "EGP",
                Instant.now()));
        ObjectProvider<CustomerAccountService> provider = Mockito.mock(ObjectProvider.class);
        Mockito.when(provider.getIfAvailable()).thenReturn(accountService);

        MockNotificationRecipientResolver resolver =
                new MockNotificationRecipientResolver(provider);

        assertEquals(
                Optional.of("mock-sms:cust-1"),
                resolver.resolveRecipient("cust-1", NotificationChannel.SMS));
        assertEquals(
                Optional.of("mock-push:cust-1"),
                resolver.resolveRecipient("cust-1", NotificationChannel.PUSH));
        assertEquals(
                Optional.of("mock-email:cust-1"),
                resolver.resolveRecipient("cust-1", NotificationChannel.EMAIL));
        assertEquals(
                Optional.empty(),
                resolver.resolveRecipient("  ", NotificationChannel.SMS));
    }
}
