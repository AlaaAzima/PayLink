package com.example.paylink.AccountsAndWallet.service;

import com.example.paylink.AccountsAndWallet.dto.LedgerEntryResponse;
import com.example.paylink.AccountsAndWallet.dto.RecordLedgerEntryRequest;
import com.example.paylink.AccountsAndWallet.dto.WalletBalanceResponse;
import com.example.paylink.AccountsAndWallet.model.WalletOwnerType;
import java.math.BigDecimal;
import java.util.List;

/**
 * Public service contract for querying derived wallet balances, reading chronological ledger
 * history, and appending immutable financial entries.
 */
public interface WalletLedgerService {

    WalletBalanceResponse getWalletBalance(String walletId);

    WalletBalanceResponse getAuthorizedWalletBalance(
            String walletId, WalletOwnerType ownerType, String ownerId);

    WalletBalanceResponse getCustomerWalletBalance(String customerId);

    WalletBalanceResponse getAgentWalletBalance(String agentId);

    WalletBalanceResponse getPlatformWalletBalance();

    List<LedgerEntryResponse> getWalletTransactionHistory(String walletId);

    List<LedgerEntryResponse> getAuthorizedWalletTransactionHistory(
            String walletId, WalletOwnerType ownerType, String ownerId);

    List<LedgerEntryResponse> getCustomerTransactionHistory(String customerId);

    List<LedgerEntryResponse> getEntriesByPaymentReference(String paymentReference);

    LedgerEntryResponse recordEntry(RecordLedgerEntryRequest request);

    LedgerEntryResponse creditTopUp(
            String walletId,
            BigDecimal amount,
            String currency,
            String eventReference,
            String description);

    LedgerEntryResponse placeHold(
            String walletId,
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String description);

    LedgerEntryResponse finalizeHold(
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
            String description);

    LedgerEntryResponse refundCompletedPayment(
            String walletId,
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String description);

    LedgerEntryResponse creditPlatformFee(
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String description);

    LedgerEntryResponse reversePlatformFee(
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String description);

    LedgerEntryResponse creditCommission(
            String agentWalletId,
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String description);

    LedgerEntryResponse clawbackCommission(
            String agentWalletId,
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String description);
}
