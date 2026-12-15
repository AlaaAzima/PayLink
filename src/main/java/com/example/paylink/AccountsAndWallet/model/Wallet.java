package com.example.paylink.AccountsAndWallet.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Wallet entity representing the 1-to-1 currency container owned by a Customer, Agent, or Platform.
 * Uses non-null (owner_type, owner_id) uniqueness so nullable foreign keys never collide in SQL
 * Server. Balances are derived strictly from immutable ledger entries.
 */
@Entity
@Table(
        name = "wallets",
        uniqueConstraints = {
            @UniqueConstraint(
                    name = "uk_wallets_owner",
                    columnNames = {"owner_type", "owner_id"})
        }
)
public class Wallet {

    @Id
    @Column(name = "wallet_id", nullable = false, length = 36)
    private String walletId;

    @Enumerated(EnumType.STRING)
    @Column(name = "owner_type", nullable = false, length = 20)
    private WalletOwnerType ownerType;

    @Column(name = "owner_id", nullable = false, length = 100)
    private String ownerId;

    @OneToOne(mappedBy = "wallet", fetch = FetchType.LAZY)
    private Customer customer;

    @OneToOne(mappedBy = "wallet", fetch = FetchType.LAZY)
    private Agent agent;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected Wallet() {
        // Required by JPA
    }

    private Wallet(
            WalletOwnerType ownerType,
            String ownerId,
            String currency,
            Instant createdAt) {
        this.walletId = UUID.randomUUID().toString();
        this.ownerType = Objects.requireNonNull(ownerType, "Owner type must not be null");
        this.ownerId = ownerId;
        if (currency == null || currency.isBlank()) {
            throw new IllegalArgumentException("Wallet currency must not be blank");
        }
        this.currency = currency.trim().toUpperCase();
        this.createdAt = Objects.requireNonNull(createdAt, "Created timestamp must not be null");
    }

    /**
     * Creates an unattached wallet for a Customer or Agent.
     */
    public static Wallet create(String currency, Instant createdAt) {
        return new Wallet(WalletOwnerType.CUSTOMER, null, currency, createdAt);
    }

    /**
     * Creates an internal platform wallet (for example, PayLink fee revenue).
     */
    public static Wallet createPlatformWallet(
            String systemCode, String currency, Instant createdAt) {
        if (systemCode == null || systemCode.isBlank()) {
            throw new IllegalArgumentException("Platform wallet system code must not be blank");
        }
        return new Wallet(
                WalletOwnerType.PLATFORM, systemCode.trim().toUpperCase(), currency, createdAt);
    }

    void attachCustomer(Customer customer) {
        Objects.requireNonNull(customer, "Customer must not be null");
        if (customer.getCustomerId() == null || customer.getCustomerId().isBlank()) {
            throw new IllegalStateException("Customer must have a valid customerId");
        }
        if (this.ownerType == WalletOwnerType.PLATFORM || this.agent != null) {
            throw new IllegalStateException("Wallet is already assigned to another owner");
        }
        if (this.customer != null && !this.customer.equals(customer)) {
            throw new IllegalStateException("Wallet is already assigned to another customer");
        }
        if (this.ownerId != null && !this.ownerId.equals(customer.getCustomerId())) {
            throw new IllegalStateException("Wallet ownerId contradicts customer relationship");
        }
        this.ownerType = WalletOwnerType.CUSTOMER;
        this.ownerId = customer.getCustomerId();
        this.customer = customer;
    }

    void attachAgent(Agent agent) {
        Objects.requireNonNull(agent, "Agent must not be null");
        if (agent.getAgentId() == null || agent.getAgentId().isBlank()) {
            throw new IllegalStateException("Agent must have a valid agentId");
        }
        if (this.ownerType == WalletOwnerType.PLATFORM || this.customer != null) {
            throw new IllegalStateException("Wallet is already assigned to another owner");
        }
        if (this.agent != null && !this.agent.equals(agent)) {
            throw new IllegalStateException("Wallet is already assigned to another agent");
        }
        if (this.ownerId != null && !this.ownerId.equals(agent.getAgentId())) {
            throw new IllegalStateException("Wallet ownerId contradicts agent relationship");
        }
        this.ownerType = WalletOwnerType.AGENT;
        this.ownerId = agent.getAgentId();
        this.agent = agent;
    }

    @PrePersist
    @PreUpdate
    void validateSingleOwner() {
        if (ownerType == null || ownerId == null || ownerId.isBlank()) {
            throw new IllegalStateException(
                    "Wallet must belong to an explicit owner (CUSTOMER, AGENT, or PLATFORM)");
        }
        switch (ownerType) {
            case CUSTOMER -> {
                if (customer == null || agent != null
                        || !ownerId.equals(customer.getCustomerId())) {
                    throw new IllegalStateException(
                            "CUSTOMER wallet must reference matching Customer and no Agent");
                }
            }
            case AGENT -> {
                if (agent == null || customer != null
                        || !ownerId.equals(agent.getAgentId())) {
                    throw new IllegalStateException(
                            "AGENT wallet must reference matching Agent and no Customer");
                }
            }
            case PLATFORM -> {
                if (customer != null || agent != null) {
                    throw new IllegalStateException(
                            "PLATFORM wallet must not reference a Customer or Agent");
                }
            }
        }
    }

    public String getWalletId() {
        return walletId;
    }

    public WalletOwnerType getOwnerType() {
        return ownerType;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public Customer getCustomer() {
        return customer;
    }

    public Agent getAgent() {
        return agent;
    }

    public String getCurrency() {
        return currency;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Long getVersion() {
        return version;
    }
}
