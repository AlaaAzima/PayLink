package com.example.paylink.AccountsAndWallet.service;

import com.example.paylink.AccountsAndWallet.dto.LedgerEntryResponse;
import com.example.paylink.AccountsAndWallet.dto.WalletBalanceResponse;
import java.math.BigDecimal;

/**
 * Public facade for the Payment Processing module to query wallet funds and execute atomic
 * hold, completion, release, and completed-payment refund movements.
 */
public interface PaymentWalletService {

    boolean hasAvailableFunds(String walletId, BigDecimal amount);

    WalletBalanceResponse getWalletBalance(String walletId);

    LedgerEntryResponse holdFunds(
            String walletId,
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String description);

    LedgerEntryResponse completeHold(
            String walletId,
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String description);

    LedgerEntryResponse releaseHold(
            String walletId,
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String paymentStatus,
            String description);

    LedgerEntryResponse refundCompletedPayment(
            String walletId,
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String paymentStatus,
            String description);
}
