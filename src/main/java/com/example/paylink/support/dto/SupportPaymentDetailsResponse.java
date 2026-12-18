package com.example.paylink.support.dto;

import com.example.paylink.AccountsAndWallet.dto.LedgerEntryResponse;
import com.example.paylink.notification.dto.NotificationResponse;
import com.example.paylink.payment.dto.response.PaymentResponse;
import com.example.paylink.payment.dto.response.PaymentTransitionResponse;
import java.util.List;

public record SupportPaymentDetailsResponse(
        PaymentResponse payment,
        List<PaymentTransitionResponse> transitions,
        List<LedgerEntryResponse> ledgerEntries,
        List<NotificationResponse> notifications
) {
}
