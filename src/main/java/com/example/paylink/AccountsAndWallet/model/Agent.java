package com.example.paylink.AccountsAndWallet.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * Agent terminal account entity owning a single EGP wallet.
 */
@Entity
@Table(name = "agents")
public class Agent implements Persistable<String> {

    @Id
    @Column(name = "agent_id", nullable = false, length = 36)
    private String agentId;

    @Column(name = "terminal_id", nullable = false, unique = true, length = 100)
    private String terminalId;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_status", nullable = false, length = 20)
    private AccountStatus accountStatus;

    @Column(name = "blocked_until")
    private Instant blockedUntil;

    @Column(name = "merchant_tier", nullable = false, length = 50)
    private String merchantTier;

    @OneToOne(cascade = CascadeType.ALL, fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "wallet_id", nullable = false, unique = true)
    private Wallet wallet;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Transient
    private boolean persisted;

    protected Agent() {
        // Required by JPA
    }

    private Agent(String terminalId, String merchantTier, Instant createdAt) {
        this.agentId = UUID.randomUUID().toString();
        this.terminalId = requireNonBlank(terminalId, "Terminal ID must not be blank");
        this.merchantTier = requireNonBlank(merchantTier, "Merchant tier must not be blank");
        this.accountStatus = AccountStatus.ACTIVE;
        this.createdAt = Objects.requireNonNull(createdAt, "Created timestamp must not be null");
    }

    /**
     * Registers a new active agent account with the specified terminal ID and merchant tier.
     */
    public static Agent register(String terminalId, String merchantTier, Instant createdAt) {
        return new Agent(terminalId, merchantTier, createdAt);
    }

    /**
     * Associates a newly initialized wallet with this agent.
     */
    public void assignWallet(Wallet wallet) {
        Objects.requireNonNull(wallet, "Wallet must not be null");
        this.wallet = wallet;
        wallet.attachAgent(this);
    }

    public boolean isBlocked() {
        return this.accountStatus == AccountStatus.BLOCKED;
    }

    public boolean isActive() {
        return this.accountStatus == AccountStatus.ACTIVE;
    }

    public void block(Instant blockedUntil) {
        this.accountStatus = AccountStatus.BLOCKED;
        this.blockedUntil = blockedUntil;
    }

    public void unblock() {
        this.accountStatus = AccountStatus.ACTIVE;
        this.blockedUntil = null;
    }

    public String getAgentId() {
        return agentId;
    }

    public String getTerminalId() {
        return terminalId;
    }

    public AccountStatus getAccountStatus() {
        return accountStatus;
    }

    public Instant getBlockedUntil() {
        return blockedUntil;
    }

    public String getMerchantTier() {
        return merchantTier;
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
        return agentId;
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
