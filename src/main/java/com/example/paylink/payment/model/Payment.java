package com.example.paylink.payment.model;

import com.example.paylink.payment.enums.PaymentStatus;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "payments",
        uniqueConstraints = {
            @UniqueConstraint(name = "uk_payment_reference", columnNames = "payment_reference"),
            @UniqueConstraint(name = "uk_payment_idempotency", columnNames = {"customer_id", "idempotency_key"})
        })
public class Payment {
    @Id
    @Column(name = "payment_id", nullable = false, updatable = false, length = 36)
    private String paymentId;

    @Column(name = "payment_reference", nullable = false, updatable = false, length = 36)
    private String reference;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private String customerId;

    @Column(name = "agent_id")
    private String agentId;

    @Column(name = "biller_id", nullable = false, updatable = false)
    private String billerId;

    @Column(name = "biller_service_id", nullable = false, updatable = false)
    private String billerServiceId;

    @Column(name = "bill_inquiry_id")
    private String billInquiryId;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false, length = 30)
    private PaymentStatus state;

    @Column(name = "principal_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal principalAmount;

    @Column(name = "service_fee", nullable = false, precision = 19, scale = 2)
    private BigDecimal serviceFee;

    @Column(name = "total_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "idempotency_key", nullable = false, updatable = false, length = 100)
    private String idempotencyKey;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected Payment() {}

    public Payment(String customerId, String agentId, String billerId,
                   String billerServiceId, String billInquiryId,
                   BigDecimal principalAmount, BigDecimal serviceFee,
                   BigDecimal totalAmount, String currency, String idempotencyKey) {
        this.paymentId = UUID.randomUUID().toString();
        this.reference = UUID.randomUUID().toString();
        this.customerId = requireText(customerId, "customerId");
        this.agentId = agentId;
        this.billerId = requireText(billerId, "billerId");
        this.billerServiceId = requireText(billerServiceId, "billerServiceId");
        this.billInquiryId = billInquiryId;
        this.principalAmount = requireMoney(principalAmount, "principalAmount");
        this.serviceFee = requireMoney(serviceFee, "serviceFee");
        this.totalAmount = requireMoney(totalAmount, "totalAmount");
        if (this.principalAmount.signum() <= 0 || this.serviceFee.signum() < 0
                || this.totalAmount.compareTo(this.principalAmount.add(this.serviceFee)) != 0) {
            throw new IllegalArgumentException("Invalid payment amounts");
        }
        this.currency = requireText(currency, "currency").toUpperCase();
        if (this.currency.length() != 3) throw new IllegalArgumentException("currency must be a 3-letter code");
        this.idempotencyKey = requireText(idempotencyKey, "idempotencyKey");
        if (this.idempotencyKey.length() > 100) throw new IllegalArgumentException("idempotencyKey exceeds 100 characters");
        this.state = PaymentStatus.INITIATED;
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() { this.updatedAt = LocalDateTime.now(); }

    public void transitionTo(PaymentStatus newState) {
        if (newState == null) throw new IllegalArgumentException("newState is required");
        this.state = newState;
    }

    public void markFailure(String reason) {
        this.failureReason = reason == null ? null : reason.substring(0, Math.min(reason.length(), 500));
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
        return value.trim();
    }

    private static BigDecimal requireMoney(BigDecimal value, String name) {
        if (value == null || value.scale() > 2) throw new IllegalArgumentException(name + " must have at most 2 decimal places");
        return value;
    }

    public String getPaymentId() { return paymentId; }
    public String getReference() { return reference; }
    public String getCustomerId() { return customerId; }
    public String getAgentId() { return agentId; }
    public String getBillerId() { return billerId; }
    public String getBillerServiceId() { return billerServiceId; }
    public String getBillInquiryId() { return billInquiryId; }
    public PaymentStatus getState() { return state; }
    public BigDecimal getPrincipalAmount() { return principalAmount; }
    public BigDecimal getServiceFee() { return serviceFee; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public String getCurrency() { return currency; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getFailureReason() { return failureReason; }
    public Long getVersion() { return version; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
