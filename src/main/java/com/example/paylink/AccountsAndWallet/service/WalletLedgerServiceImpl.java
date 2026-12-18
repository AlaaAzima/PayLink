package com.example.paylink.AccountsAndWallet.service;

import com.example.paylink.AccountsAndWallet.config.PlatformWalletInitializer;
import com.example.paylink.AccountsAndWallet.dto.LedgerEntryResponse;
import com.example.paylink.AccountsAndWallet.dto.RecordLedgerEntryRequest;
import com.example.paylink.AccountsAndWallet.dto.WalletBalanceResponse;
import com.example.paylink.AccountsAndWallet.exception.AccountNotFoundException;
import com.example.paylink.AccountsAndWallet.exception.DuplicateLedgerEntryException;
import com.example.paylink.AccountsAndWallet.exception.InsufficientBalanceException;
import com.example.paylink.AccountsAndWallet.exception.InvalidLedgerOperationException;
import com.example.paylink.AccountsAndWallet.model.LedgerEntry;
import com.example.paylink.AccountsAndWallet.model.LedgerEntryType;
import com.example.paylink.AccountsAndWallet.model.Wallet;
import com.example.paylink.AccountsAndWallet.model.WalletOwnerType;
import com.example.paylink.AccountsAndWallet.repository.LedgerEntryRepository;
import com.example.paylink.AccountsAndWallet.repository.WalletRepository;
import com.example.paylink.AccountsAndWallet.service.LedgerBalanceCalculator.DerivedBalances;
import com.example.paylink.audit.service.AuditLogService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional service enforcing append-only ledger integrity, pessimistic wallet locking,
 * idempotent event recording, and derived EGP balance calculations.
 */
@Service
public class WalletLedgerServiceImpl implements WalletLedgerService {

    private final WalletRepository walletRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final LedgerBalanceCalculator balanceCalculator;
    private final AuditLogService auditLogService;

    public WalletLedgerServiceImpl(
            WalletRepository walletRepository,
            LedgerEntryRepository ledgerEntryRepository,
            LedgerBalanceCalculator balanceCalculator) {
        this(walletRepository, ledgerEntryRepository, balanceCalculator, null);
    }

    @Autowired
    public WalletLedgerServiceImpl(
            WalletRepository walletRepository,
            LedgerEntryRepository ledgerEntryRepository,
            LedgerBalanceCalculator balanceCalculator,
            AuditLogService auditLogService) {
        this.walletRepository = walletRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.balanceCalculator = balanceCalculator;
        this.auditLogService = auditLogService;
    }

    @Override
    @Transactional(readOnly = true)
    public WalletBalanceResponse getWalletBalance(String walletId) {
        Wallet wallet = findWalletOrThrow(walletId);
        return buildBalanceResponse(wallet);
    }

    @Override
    @Transactional(readOnly = true)
    public WalletBalanceResponse getAuthorizedWalletBalance(
            String walletId, WalletOwnerType ownerType, String ownerId) {
        Wallet wallet = findAuthorizedWalletOrThrow(walletId, ownerType, ownerId);
        return buildBalanceResponse(wallet);
    }

    @Override
    @Transactional(readOnly = true)
    public WalletBalanceResponse getCustomerWalletBalance(String customerId) {
        Wallet wallet = walletRepository.findByCustomer_CustomerId(customerId)
                .orElseThrow(() -> new AccountNotFoundException(
                        "Wallet not found for customer: " + customerId));
        return buildBalanceResponse(wallet);
    }

    @Override
    @Transactional(readOnly = true)
    public WalletBalanceResponse getAgentWalletBalance(String agentId) {
        Wallet wallet = walletRepository.findByAgent_AgentId(agentId)
                .orElseThrow(() -> new AccountNotFoundException(
                        "Wallet not found for agent: " + agentId));
        return buildBalanceResponse(wallet);
    }

    @Override
    @Transactional(readOnly = true)
    public WalletBalanceResponse getPlatformWalletBalance() {
        Wallet wallet = walletRepository
                .findByOwnerTypeAndOwnerId(
                        WalletOwnerType.PLATFORM,
                        PlatformWalletInitializer.PAYLINK_REVENUE_SYSTEM_CODE)
                .orElseThrow(() -> new AccountNotFoundException(
                        "Platform revenue wallet is not initialized"));
        return buildBalanceResponse(wallet);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LedgerEntryResponse> getWalletTransactionHistory(String walletId) {
        findWalletOrThrow(walletId);
        return ledgerEntryRepository
                .findByWallet_WalletIdOrderByOccurredAtAscEntryIdAsc(walletId)
                .stream()
                .map(this::mapToEntryResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<LedgerEntryResponse> getAuthorizedWalletTransactionHistory(
            String walletId, WalletOwnerType ownerType, String ownerId) {
        Wallet wallet = findAuthorizedWalletOrThrow(walletId, ownerType, ownerId);
        return ledgerEntryRepository
                .findByWallet_WalletIdOrderByOccurredAtAscEntryIdAsc(wallet.getWalletId())
                .stream()
                .map(this::mapToEntryResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<LedgerEntryResponse> getCustomerTransactionHistory(String customerId) {
        Wallet wallet = walletRepository.findByCustomer_CustomerId(customerId)
                .orElseThrow(() -> new AccountNotFoundException(
                        "Wallet not found for customer: " + customerId));
        return ledgerEntryRepository
                .findByWallet_WalletIdOrderByOccurredAtAscEntryIdAsc(wallet.getWalletId())
                .stream()
                .map(this::mapToEntryResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<LedgerEntryResponse> getEntriesByPaymentReference(String paymentReference) {
        if (paymentReference == null || paymentReference.isBlank()) {
            return List.of();
        }
        return ledgerEntryRepository
                .findByPaymentReferenceOrderByOccurredAtAscEntryIdAsc(paymentReference.trim())
                .stream()
                .map(this::mapToEntryResponse)
                .toList();
    }

    @Override
    @Transactional
    public LedgerEntryResponse recordEntry(RecordLedgerEntryRequest request) {
        Objects.requireNonNull(request, "Ledger entry request must not be null");
        Wallet wallet = walletRepository.findByIdForUpdate(request.walletId())
                .orElseThrow(() -> new AccountNotFoundException(
                        "Wallet not found with id: " + request.walletId()));
        return appendLockedEntry(
                wallet,
                request.entryType(),
                request.amount(),
                request.currency(),
                request.paymentId(),
                request.paymentReference(),
                request.eventReference(),
                request.description());
    }

    @Override
    @Transactional
    public LedgerEntryResponse creditTopUp(
            String walletId,
            BigDecimal amount,
            String currency,
            String eventReference,
            String description) {
        return recordEntry(new RecordLedgerEntryRequest(
                walletId,
                LedgerEntryType.TOP_UP,
                amount,
                currency,
                null,
                null,
                eventReference,
                description));
    }

    @Override
    @Transactional
    public LedgerEntryResponse placeHold(
            String walletId,
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String description) {
        return recordEntry(new RecordLedgerEntryRequest(
                walletId,
                LedgerEntryType.HOLD,
                amount,
                currency,
                paymentId,
                paymentReference,
                eventReference,
                description));
    }

    @Override
    @Transactional
    public LedgerEntryResponse finalizeHold(
            String walletId,
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String description) {
        return recordEntry(new RecordLedgerEntryRequest(
                walletId,
                LedgerEntryType.FINAL_CHARGE,
                amount,
                currency,
                paymentId,
                paymentReference,
                eventReference,
                description));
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
            String description) {
        return recordEntry(new RecordLedgerEntryRequest(
                walletId,
                LedgerEntryType.HOLD_RELEASE,
                amount,
                currency,
                paymentId,
                paymentReference,
                eventReference,
                description));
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
            String description) {
        return recordEntry(new RecordLedgerEntryRequest(
                walletId,
                LedgerEntryType.REFUND,
                amount,
                currency,
                paymentId,
                paymentReference,
                eventReference,
                description));
    }

    @Override
    @Transactional
    public LedgerEntryResponse creditPlatformFee(
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String description) {
        // FEE_CREDIT is append-only and enforces idempotency via uk_ledger_event_reference;
        // avoid a pessimistic write lock on the single platform wallet row across concurrent payments.
        Wallet platformWallet = findPlatformWallet();
        return appendLockedEntry(
                platformWallet,
                LedgerEntryType.FEE_CREDIT,
                amount,
                currency,
                paymentId,
                paymentReference,
                eventReference,
                description);
    }

    @Override
    @Transactional
    public LedgerEntryResponse reversePlatformFee(
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String description) {
        Wallet platformWallet = findPlatformWalletForUpdate();
        return appendLockedEntry(
                platformWallet,
                LedgerEntryType.FEE_REVERSAL,
                amount,
                currency,
                paymentId,
                paymentReference,
                eventReference,
                description);
    }

    @Override
    @Transactional
    public LedgerEntryResponse creditCommission(
            String agentWalletId,
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String description) {
        return recordEntry(new RecordLedgerEntryRequest(
                agentWalletId,
                LedgerEntryType.COMMISSION_CREDIT,
                amount,
                currency,
                paymentId,
                paymentReference,
                eventReference,
                description));
    }

    @Override
    @Transactional
    public LedgerEntryResponse clawbackCommission(
            String agentWalletId,
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String description) {
        return recordEntry(new RecordLedgerEntryRequest(
                agentWalletId,
                LedgerEntryType.COMMISSION_CLAWBACK,
                amount,
                currency,
                paymentId,
                paymentReference,
                eventReference,
                description));
    }

    private LedgerEntryResponse appendLockedEntry(
            Wallet wallet,
            LedgerEntryType entryType,
            BigDecimal rawAmount,
            String rawCurrency,
            String paymentId,
            String paymentReference,
            String rawEventReference,
            String description) {
        if (entryType == null) {
            throw new InvalidLedgerOperationException("Ledger entry type must not be null");
        }
        if (rawAmount == null || rawAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidLedgerOperationException("Ledger amount must be greater than zero");
        }
        BigDecimal normalizedAmount = rawAmount.setScale(2, RoundingMode.HALF_EVEN);
        if (rawCurrency == null || rawCurrency.isBlank()) {
            throw new InvalidLedgerOperationException("Currency must not be blank");
        }
        String normalizedCurrency = rawCurrency.trim().toUpperCase();
        if (!normalizedCurrency.equals(wallet.getCurrency())) {
            throw new InvalidLedgerOperationException(
                    "Currency " + normalizedCurrency + " does not match wallet currency "
                            + wallet.getCurrency());
        }
        if (rawEventReference == null || rawEventReference.isBlank()) {
            throw new InvalidLedgerOperationException("Event reference must not be blank");
        }
        String normalizedEventRef = rawEventReference.trim();
        String normalizedPaymentRef =
                (paymentReference == null || paymentReference.isBlank())
                        ? null
                        : paymentReference.trim();

        if ((entryType == LedgerEntryType.HOLD
                || entryType == LedgerEntryType.FINAL_CHARGE
                || entryType == LedgerEntryType.HOLD_RELEASE
                || entryType == LedgerEntryType.REFUND)
                && normalizedPaymentRef == null) {
            throw new InvalidLedgerOperationException(
                    "Payment reference is required for " + entryType);
        }

        var existingOpt = ledgerEntryRepository.findByEventReference(normalizedEventRef);
        if (existingOpt.isPresent()) {
            return verifyIdempotentReplay(
                    existingOpt.get(),
                    wallet,
                    entryType,
                    normalizedAmount,
                    normalizedPaymentRef,
                    normalizedEventRef);
        }

        validateOwnerCompatibility(wallet, entryType);
        validateSufficientFunds(wallet, entryType, normalizedAmount, normalizedPaymentRef);

        LedgerEntry entry = LedgerEntry.create(
                wallet,
                entryType,
                normalizedAmount,
                normalizedCurrency,
                paymentId,
                normalizedPaymentRef,
                normalizedEventRef,
                description,
                Instant.now());

        try {
            LedgerEntry saved = ledgerEntryRepository.saveAndFlush(entry);
            recordAuditForLedgerEntry(saved, wallet);
            return mapToEntryResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            return ledgerEntryRepository.findByEventReference(normalizedEventRef)
                    .map(existing -> verifyIdempotentReplay(
                            existing,
                            wallet,
                            entryType,
                            normalizedAmount,
                            normalizedPaymentRef,
                            normalizedEventRef))
                    .orElseThrow(() -> new DuplicateLedgerEntryException(
                            "Duplicate financial event reference: " + normalizedEventRef));
        }
    }

    private LedgerEntryResponse verifyIdempotentReplay(
            LedgerEntry existing,
            Wallet wallet,
            LedgerEntryType entryType,
            BigDecimal normalizedAmount,
            String normalizedPaymentRef,
            String eventReference) {
        boolean sameWallet = existing.getWallet().getWalletId().equals(wallet.getWalletId());
        boolean sameType = existing.getEntryType() == entryType;
        boolean sameAmount = existing.getAmount().compareTo(normalizedAmount) == 0;
        boolean samePaymentRef = Objects.equals(
                existing.getPaymentReference(), normalizedPaymentRef);
        if (sameWallet && sameType && sameAmount && samePaymentRef) {
            return mapToEntryResponse(existing);
        }
        throw new DuplicateLedgerEntryException(
                "Event reference already recorded with different ledger parameters: "
                        + eventReference);
    }

    private void validateOwnerCompatibility(Wallet wallet, LedgerEntryType entryType) {
        WalletOwnerType ownerType = wallet.getOwnerType();
        switch (entryType) {
            case FEE_CREDIT, FEE_REVERSAL -> {
                if (ownerType != WalletOwnerType.PLATFORM) {
                    throw new InvalidLedgerOperationException(
                            entryType + " can only be recorded on a PLATFORM wallet");
                }
            }
            case COMMISSION_CREDIT, COMMISSION_CLAWBACK -> {
                if (ownerType != WalletOwnerType.AGENT) {
                    throw new InvalidLedgerOperationException(
                            entryType + " can only be recorded on an AGENT wallet");
                }
            }
            case TOP_UP, HOLD, HOLD_RELEASE, FINAL_CHARGE, REFUND -> {
                if (ownerType == WalletOwnerType.PLATFORM) {
                    throw new InvalidLedgerOperationException(
                            entryType + " cannot be recorded on a PLATFORM wallet");
                }
            }
        }
    }

    private void validateSufficientFunds(
            Wallet wallet,
            LedgerEntryType entryType,
            BigDecimal amount,
            String paymentReference) {
        if (entryType == LedgerEntryType.REFUND) {
            BigDecimal remainingRefundable = balanceCalculator.calculateRemainingRefundableForPayment(
                    ledgerEntryRepository.sumAmountsByEntryTypeForPayment(
                            wallet.getWalletId(), paymentReference));
            if (remainingRefundable.compareTo(BigDecimal.ZERO) <= 0) {
                throw new InvalidLedgerOperationException(
                        "No refundable completed charge exists for payment reference "
                                + paymentReference + " in wallet " + wallet.getWalletId());
            }
            if (remainingRefundable.compareTo(amount) < 0) {
                throw new InvalidLedgerOperationException(
                        "Refund amount " + amount + " exceeds remaining refundable amount "
                                + remainingRefundable + " for payment reference "
                                + paymentReference);
            }
            return;
        }
        if (entryType != LedgerEntryType.HOLD
                && entryType != LedgerEntryType.FINAL_CHARGE
                && entryType != LedgerEntryType.HOLD_RELEASE) {
            return;
        }
        DerivedBalances balances = balanceCalculator.calculate(
                ledgerEntryRepository.sumAmountsByEntryType(wallet.getWalletId()));
        if (entryType == LedgerEntryType.HOLD
                && balances.availableBalance().compareTo(amount) < 0) {
            throw new InsufficientBalanceException(
                    "Insufficient available balance in wallet " + wallet.getWalletId()
                            + ": available=" + balances.availableBalance()
                            + ", requested=" + amount);
        }
        if (entryType == LedgerEntryType.FINAL_CHARGE
                || entryType == LedgerEntryType.HOLD_RELEASE) {
            if (balances.heldBalance().compareTo(amount) < 0) {
                throw new InsufficientBalanceException(
                        "Insufficient held balance in wallet " + wallet.getWalletId()
                                + ": held=" + balances.heldBalance()
                                + ", requested=" + amount);
            }
            BigDecimal paymentHeld = balanceCalculator.calculateHeldBalanceForPayment(
                    ledgerEntryRepository.sumAmountsByEntryTypeForPayment(
                            wallet.getWalletId(), paymentReference));
            if (paymentHeld.compareTo(amount) < 0) {
                throw new InsufficientBalanceException(
                        "Insufficient held balance for payment reference " + paymentReference
                                + " in wallet " + wallet.getWalletId()
                                + ": paymentHeld=" + paymentHeld
                                + ", requested=" + amount);
            }
        }
    }

    private Wallet findWalletOrThrow(String walletId) {
        return walletRepository.findById(walletId)
                .orElseThrow(() -> new AccountNotFoundException(
                        "Wallet not found with id: " + walletId));
    }

    private Wallet findAuthorizedWalletOrThrow(
            String walletId, WalletOwnerType ownerType, String ownerId) {
        if (walletId == null || walletId.isBlank()
                || ownerType == null
                || ownerType == WalletOwnerType.PLATFORM
                || ownerId == null || ownerId.isBlank()) {
            throw new AccountNotFoundException("Wallet not found with id: " + walletId);
        }
        return walletRepository
                .findByWalletIdAndOwnerTypeAndOwnerId(
                        walletId.trim(), ownerType, ownerId.trim())
                .orElseThrow(() -> new AccountNotFoundException(
                        "Wallet not found with id: " + walletId));
    }

    private Wallet findPlatformWallet() {
        return walletRepository
                .findByOwnerTypeAndOwnerId(
                        WalletOwnerType.PLATFORM,
                        PlatformWalletInitializer.PAYLINK_REVENUE_SYSTEM_CODE)
                .orElseThrow(() -> new AccountNotFoundException(
                        "Platform revenue wallet is not initialized"));
    }

    private Wallet findPlatformWalletForUpdate() {
        return walletRepository
                .findByOwnerForUpdate(
                        WalletOwnerType.PLATFORM,
                        PlatformWalletInitializer.PAYLINK_REVENUE_SYSTEM_CODE)
                .orElseThrow(() -> new AccountNotFoundException(
                        "Platform revenue wallet is not initialized"));
    }

    private WalletBalanceResponse buildBalanceResponse(Wallet wallet) {
        DerivedBalances balances = balanceCalculator.calculate(
                ledgerEntryRepository.sumAmountsByEntryType(wallet.getWalletId()));
        return new WalletBalanceResponse(
                wallet.getWalletId(),
                wallet.getOwnerType(),
                wallet.getOwnerId(),
                wallet.getCurrency(),
                balances.availableBalance(),
                balances.heldBalance(),
                balances.totalBalance(),
                Instant.now());
    }

    private LedgerEntryResponse mapToEntryResponse(LedgerEntry entry) {
        return new LedgerEntryResponse(
                entry.getEntryId(),
                entry.getWallet().getWalletId(),
                entry.getEntryType(),
                entry.getAmount(),
                entry.getCurrency(),
                entry.getPaymentId(),
                entry.getPaymentReference(),
                entry.getEventReference(),
                entry.getDescription(),
                entry.getOccurredAt());
    }

    private void recordAuditForLedgerEntry(LedgerEntry entry, Wallet wallet) {
        if (auditLogService == null) {
            return;
        }
        String actorId = wallet.getOwnerId() != null ? wallet.getOwnerId() : wallet.getWalletId();
        String actorRole = wallet.getOwnerType() != null ? wallet.getOwnerType().name() : "SYSTEM";
        String reason = entry.getDescription() != null && !entry.getDescription().isBlank()
                ? entry.getDescription()
                : "Wallet ledger entry " + entry.getEntryType().name()
                        + (entry.getPaymentReference() != null
                                ? " for payment " + entry.getPaymentReference() : "");
        auditLogService.record(
                actorId,
                actorRole,
                "LEDGER_" + entry.getEntryType().name(),
                "WALLET_LEDGER",
                entry.getEntryId(),
                entry.getAmount(),
                null,
                entry.getEventReference(),
                reason);
    }
}
