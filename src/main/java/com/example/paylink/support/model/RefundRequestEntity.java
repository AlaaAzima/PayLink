package com.example.paylink.support.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "refund_requests")
public class RefundRequestEntity {

    @Id
    @Column(name = "refund_request_id", nullable = false, length = 36)
    private String refundRequestId;

    @Column(name = "payment_id", nullable = false, length = 36)
    private String paymentId;

    @Column(name = "payment_reference", nullable = false, length = 36)
    private String paymentReference;

    @Column(name = "customer_id", nullable = false, length = 36)
    private String customerId;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private RefundRequestStatus status;

    @Column(name = "approved_by_support_id", length = 100)
    private String approvedBySupportId;

    @Column(name = "decision_reason", length = 500)
    private String decisionReason;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    protected RefundRequestEntity() {
    }

    public RefundRequestEntity(
            String paymentId,
            String paymentReference,
            String customerId,
            BigDecimal amount,
            String reason) {
        this.refundRequestId = UUID.randomUUID().toString();
        this.paymentId = paymentId;
        this.paymentReference = paymentReference;
        this.customerId = customerId;
        this.amount = amount;
        this.reason = reason;
        this.status = RefundRequestStatus.PENDING;
        this.requestedAt = Instant.now();
    }

    public void approve(String supportId, String decisionReason) {
        this.status = RefundRequestStatus.APPROVED;
        this.approvedBySupportId = supportId;
        this.decisionReason = decisionReason;
        this.decidedAt = Instant.now();
    }

    public void reject(String supportId, String decisionReason) {
        this.status = RefundRequestStatus.REJECTED;
        this.approvedBySupportId = supportId;
        this.decisionReason = decisionReason;
        this.decidedAt = Instant.now();
    }

    public String getRefundRequestId() { return refundRequestId; }
    public String getPaymentId() { return paymentId; }
    public String getPaymentReference() { return paymentReference; }
    public String getCustomerId() { return customerId; }
    public BigDecimal getAmount() { return amount; }
    public String getReason() { return reason; }
    public RefundRequestStatus getStatus() { return status; }
    public String getApprovedBySupportId() { return approvedBySupportId; }
    public String getDecisionReason() { return decisionReason; }
    public Instant getRequestedAt() { return requestedAt; }
    public Instant getDecidedAt() { return decidedAt; }
}
