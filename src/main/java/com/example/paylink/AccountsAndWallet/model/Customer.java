package com.example.paylink.AccountsAndWallet.model;

import com.example.paylink.AccountsAndWallet.exception.AccountBlockedException;
import com.example.paylink.AccountsAndWallet.exception.InvalidVerificationUpgradeException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * Customer account entity owning a verification level and a single EGP wallet.
 */
@Entity
@Table(name = "customers")
public class Customer implements Persistable<String> {

    @Id
    @Column(name = "customer_id", nullable = false, length = 36)
    private String customerId;

    @Column(name = "identifier", nullable = false, unique = true, length = 100)
    private String identifier;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_status", nullable = false, length = 20)
    private AccountStatus accountStatus;

    @Column(name = "blocked_until")
    private Instant blockedUntil;

    @Column(name = "block_reason", length = 255)
    private String blockReason;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "verification_level_id", nullable = false)
    private VerificationLevel verificationLevel;

    @OneToOne(cascade = CascadeType.ALL, fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "wallet_id", nullable = false, unique = true)
    private Wallet wallet;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Transient
    private boolean persisted;

    protected Customer() {
        // Required by JPA
    }

    private Customer(String identifier, VerificationLevel verificationLevel, Instant createdAt) {
        this.customerId = UUID.randomUUID().toString();
        this.identifier = requireNonBlank(identifier, "Customer identifier must not be blank");
        this.verificationLevel = Objects.requireNonNull(
                verificationLevel, "Verification level must not be null");
        this.accountStatus = AccountStatus.ACTIVE;
        this.createdAt = Objects.requireNonNull(createdAt, "Created timestamp must not be null");
    }

    /**
     * Registers a new active customer with the provided initial verification level.
     */
    public static Customer register(
            String identifier, VerificationLevel initialLevel, Instant createdAt) {
        return new Customer(identifier, initialLevel, createdAt);
    }

    /**
     * Associates a newly initialized wallet with this customer.
     */
    public void assignWallet(Wallet wallet) {
        Objects.requireNonNull(wallet, "Wallet must not be null");
        this.wallet = wallet;
        wallet.attachCustomer(this);
    }

    /**
     * Upgrades an active Basic customer account to the Verified tier.
     */
    public void upgradeTo(VerificationLevel targetLevel) {
        upgradeTo(targetLevel, Instant.now());
    }

    /**
     * Upgrades an active Basic customer account to the Verified tier using the supplied timestamp
     * to evaluate whether any temporary block has expired.
     */
    public void upgradeTo(VerificationLevel targetLevel, Instant now) {
        Objects.requireNonNull(now, "Current timestamp must not be null");
        unblockIfExpired(now);
        if (isBlocked(now)) {
            throw new AccountBlockedException(
                    "Cannot upgrade verification level while customer account is blocked");
        }
        if (this.verificationLevel.getTier() == VerificationTier.VERIFIED) {
            throw new InvalidVerificationUpgradeException(
                    "Customer account is already at VERIFIED level");
        }
        if (targetLevel == null || targetLevel.getTier() != VerificationTier.VERIFIED) {
            throw new InvalidVerificationUpgradeException(
                    "Customer account can only be upgraded to VERIFIED level");
        }
        this.verificationLevel = targetLevel;
    }

    /**
     * Returns whether this customer account is currently blocked at the current system time.
     */
    public boolean isBlocked() {
        return isBlocked(Instant.now());
    }

    /**
     * Returns whether this customer account is blocked according to the supplied {@link Clock}.
     */
    public boolean isBlocked(Clock clock) {
        Objects.requireNonNull(clock, "Clock must not be null");
        return isBlocked(clock.instant());
    }

    /**
     * Returns whether this customer account is blocked at {@code now}. Permanent blocks
     * ({@code blockedUntil == null}) always remain blocked; temporary blocks remain blocked up to
     * and including {@code blockedUntil} and expire strictly after {@code blockedUntil}.
     */
    public boolean isBlocked(Instant now) {
        return AccountBlockSupport.isBlocked(this.accountStatus, this.blockedUntil, now);
    }

    /**
     * Returns whether this customer account is active at the current system time.
     */
    public boolean isActive() {
        return isActive(Instant.now());
    }

    /**
     * Returns whether this customer account is active according to the supplied {@link Clock}.
     */
    public boolean isActive(Clock clock) {
        Objects.requireNonNull(clock, "Clock must not be null");
        return isActive(clock.instant());
    }

    /**
     * Returns whether this customer account is active at {@code now}.
     */
    public boolean isActive(Instant now) {
        return !isBlocked(now);
    }

    /**
     * Returns the effective account status at {@code now}, treating expired temporary blocks as
     * {@link AccountStatus#ACTIVE} while preserving permanent blocks.
     */
    public AccountStatus getEffectiveAccountStatus(Instant now) {
        return isBlocked(now) ? AccountStatus.BLOCKED : AccountStatus.ACTIVE;
    }

    /**
     * Transitions the customer back to {@link AccountStatus#ACTIVE} if and only if a temporary
     * block ({@code blockedUntil != null}) has expired strictly before {@code now}. Permanent
     * blocks are never unblocked automatically.
     */
    public boolean unblockIfExpired(Instant now) {
        if (AccountBlockSupport.isTemporaryBlockExpired(
                this.accountStatus, this.blockedUntil, now)) {
            unblock();
            return true;
        }
        return false;
    }

    /**
     * Blocks the customer account with an explicit reason and optional expiry timestamp.
     */
    public void block(String reason, Instant blockedUntil) {
        this.accountStatus = AccountStatus.BLOCKED;
        this.blockReason = requireNonBlank(reason, "Block reason must not be blank");
        this.blockedUntil = blockedUntil;
    }

    /**
     * Restores a blocked customer account back to active status.
     */
    public void unblock() {
        this.accountStatus = AccountStatus.ACTIVE;
        this.blockReason = null;
        this.blockedUntil = null;
    }

    public BigDecimal getDailyPaymentLimit() {
        return verificationLevel.getDailyLimit();
    }

    public VerificationTier getVerificationTier() {
        return verificationLevel.getTier();
    }

    public String getCustomerId() {
        return customerId;
    }

    public String getIdentifier() {
        return identifier;
    }

    public AccountStatus getAccountStatus() {
        return accountStatus;
    }

    public Instant getBlockedUntil() {
        return blockedUntil;
    }

    public String getBlockReason() {
        return blockReason;
    }

    public VerificationLevel getVerificationLevel() {
        return verificationLevel;
    }

    public Wallet getWallet() {
        return wallet;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @PostPersist
    @PostLoad
    void markPersisted() {
        this.persisted = true;
    }

    @Override
    public String getId() {
        return customerId;
    }

    @Override
    public boolean isNew() {
        return !persisted;
    }

    private static String requireNonBlank(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }
}
