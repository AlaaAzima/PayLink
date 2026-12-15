package com.example.paylink.AccountsAndWallet.service;

import com.example.paylink.AccountsAndWallet.dto.LedgerEntryResponse;
import com.example.paylink.AccountsAndWallet.dto.WalletBalanceResponse;
import com.example.paylink.AccountsAndWallet.exception.InvalidLedgerOperationException;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default implementation of {@link PaymentWalletService} enforcing payment-state preconditions
 * (for example, refusing hold release while a payment is UNKNOWN) and delegating ledger writes
 * to {@link WalletLedgerService}.
 */
@Service
public class PaymentWalletServiceImpl implements PaymentWalletService {

    private static final String STATUS_FAILED = "FAILED";
    private static final String STATUS_COMPLETED = "COMPLETED";

    private final WalletLedgerService walletLedgerService;

    public PaymentWalletServiceImpl(WalletLedgerService walletLedgerService) {
        this.walletLedgerService = walletLedgerService;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasAvailableFunds(String walletId, BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidLedgerOperationException("Requested amount must be greater than zero");
        }
        WalletBalanceResponse balance = walletLedgerService.getWalletBalance(walletId);
        return balance.availableBalance().compareTo(amount) >= 0;
    }

    @Override
    @Transactional(readOnly = true)
    public WalletBalanceResponse getWalletBalance(String walletId) {
        return walletLedgerService.getWalletBalance(walletId);
    }

    @Override
    @Transactional
    public LedgerEntryResponse holdFunds(
            String walletId,
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String description) {
        return walletLedgerService.placeHold(
                walletId,
                amount,
                currency,
                paymentId,
                paymentReference,
                eventReference,
                description);
    }

    @Override
    @Transactional
    public LedgerEntryResponse completeHold(
            String walletId,
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String description) {
        return walletLedgerService.finalizeHold(
                walletId,
                amount,
                currency,
                paymentId,
                paymentReference,
                eventReference,
                description);
    }

    @Override
    @Transactional
    public LedgerEntryResponse releaseHold(
            String walletId,
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String paymentStatus,
            String description) {
        if (paymentStatus == null || !STATUS_FAILED.equalsIgnoreCase(paymentStatus.trim())) {
            throw new InvalidLedgerOperationException(
                    "Held funds cannot be released unless payment status is FAILED (current: "
                            + paymentStatus + ")");
        }
        return walletLedgerService.releaseHold(
                walletId,
                amount,
                currency,
                paymentId,
                paymentReference,
                eventReference,
                description);
    }

    @Override
    @Transactional
    public LedgerEntryResponse refundCompletedPayment(
            String walletId,
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String paymentStatus,
            String description) {
        if (paymentStatus == null || !STATUS_COMPLETED.equalsIgnoreCase(paymentStatus.trim())) {
            throw new InvalidLedgerOperationException(
                    "Completed-payment refund requires COMPLETED status (current: "
                            + paymentStatus + ")");
        }
        return walletLedgerService.refundCompletedPayment(
                walletId,
                amount,
                currency,
                paymentId,
                paymentReference,
                eventReference,
                description);
    }
}
