package com.example.paylink.AccountsAndWallet.model;

import com.example.paylink.AccountsAndWallet.exception.ImmutableLedgerException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PreRemove;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * Append-only immutable ledger entry recording a single committed financial event on a wallet.
 * All persisted columns are non-updatable and entity updates or deletions are rejected.
 */
@Entity
@Immutable
@Table(
        name = "ledger_entries",
        indexes = {
            @Index(name = "idx_ledger_wallet_occurred", columnList = "wallet_id, occurred_at"),
            @Index(name = "idx_ledger_payment_ref", columnList = "payment_reference")
        }
)
public class LedgerEntry {

    @Id
    @Column(name = "entry_id", nullable = false, updatable = false, length = 36)
    private String entryId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "wallet_id", nullable = false, updatable = false)
    private Wallet wallet;

    @Enumerated(EnumType.STRING)
    @Column(name = "entry_type", nullable = false, updatable = false, length = 30)
    private LedgerEntryType entryType;

    @Column(name = "amount", nullable = false, updatable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, updatable = false, length = 3)
    private String currency;

    @Column(name = "payment_id", updatable = false, length = 64)
    private String paymentId;

    @Column(name = "payment_reference", updatable = false, length = 100)
    private String paymentReference;

    @Column(name = "event_reference", nullable = false, unique = true, updatable = false,
            length = 150)
    private String eventReference;

    @Column(name = "description", updatable = false, length = 255)
    private String description;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    protected LedgerEntry() {
        // Required by JPA
    }

    private LedgerEntry(
            Wallet wallet,
            LedgerEntryType entryType,
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String description,
            Instant occurredAt) {
        this.entryId = UUID.randomUUID().toString();
        this.wallet = Objects.requireNonNull(wallet, "Wallet must not be null");
        this.entryType = Objects.requireNonNull(entryType, "Entry type must not be null");
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Ledger entry amount must be greater than zero");
        }
        this.amount = amount.setScale(2, RoundingMode.HALF_EVEN);
        if (currency == null || currency.isBlank()) {
            throw new IllegalArgumentException("Currency must not be blank");
        }
        String normalizedCurrency = currency.trim().toUpperCase();
        if (!normalizedCurrency.equals(wallet.getCurrency())) {
            throw new IllegalArgumentException(
                    "Ledger entry currency " + normalizedCurrency
                            + " does not match wallet currency " + wallet.getCurrency());
        }
        this.currency = normalizedCurrency;
        this.paymentId = normalizeOptional(paymentId);
        this.paymentReference = normalizeOptional(paymentReference);
        if (eventReference == null || eventReference.isBlank()) {
            throw new IllegalArgumentException("Event reference must not be blank");
        }
        this.eventReference = eventReference.trim();
        this.description = normalizeOptional(description);
        this.occurredAt = Objects.requireNonNull(occurredAt, "Occurred timestamp must not be null");
    }

    /**
     * Creates a new immutable ledger entry for a financial event.
     */
    public static LedgerEntry create(
            Wallet wallet,
            LedgerEntryType entryType,
            BigDecimal amount,
            String currency,
            String paymentId,
            String paymentReference,
            String eventReference,
            String description,
            Instant occurredAt) {
        return new LedgerEntry(
                wallet,
                entryType,
                amount,
                currency,
                paymentId,
                paymentReference,
                eventReference,
                description,
                occurredAt);
    }

    @PreUpdate
    void preventUpdate() {
        throw new ImmutableLedgerException(
                "Historical ledger entries are immutable and cannot be updated");
    }

    @PreRemove
    void preventDelete() {
        throw new ImmutableLedgerException(
                "Historical ledger entries are immutable and cannot be deleted");
    }

    public String getEntryId() {
        return entryId;
    }

    public Wallet getWallet() {
        return wallet;
    }

    public LedgerEntryType getEntryType() {
        return entryType;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getPaymentId() {
        return paymentId;
    }

    public String getPaymentReference() {
        return paymentReference;
    }

    public String getEventReference() {
        return eventReference;
    }

    public String getDescription() {
        return description;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    private static String normalizeOptional(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
