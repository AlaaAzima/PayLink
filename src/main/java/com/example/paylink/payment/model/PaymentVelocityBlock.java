package com.example.paylink.payment.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Payment-owned temporary block created by the velocity rule (more than 5 payments in 60
 * seconds blocks the account for 10 minutes, Brief 2.6). Fraud Checks only defines the provider
 * port; Payment Processing persists the block so the next fraud check sees it.
 */
@Entity
@Table(name = "payment_velocity_blocks")
public class PaymentVelocityBlock {

    @Id
    @Column(name = "block_id", nullable = false, length = 36)
    private String blockId;

    @Column(name = "account_id", nullable = false, unique = true, length = 36)
    private String accountId;

    @Column(name = "blocked_until", nullable = false)
    private LocalDateTime blockedUntil;

    @Column(name = "reason", length = 255)
    private String reason;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected PaymentVelocityBlock() {
    }

    public PaymentVelocityBlock(String accountId, LocalDateTime blockedUntil, String reason) {
        this.blockId = UUID.randomUUID().toString();
        this.accountId = accountId;
        this.blockedUntil = blockedUntil;
        this.reason = reason;
        this.createdAt = LocalDateTime.now();
    }

    public boolean isActiveAt(LocalDateTime now) {
        return blockedUntil != null && blockedUntil.isAfter(now);
    }

    public void extendUntil(LocalDateTime blockedUntil, String reason) {
        this.blockedUntil = blockedUntil;
        this.reason = reason;
    }

    public String getBlockId() { return blockId; }
    public String getAccountId() { return accountId; }
    public LocalDateTime getBlockedUntil() { return blockedUntil; }
    public String getReason() { return reason; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
