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

    @Column(name = "wallet_id", length = 36)
    private String walletId;

    @Column(name = "biller_id", nullable = false, updatable = false)
    private String billerId;

    @Column(name = "biller_name", length = 120)
    private String billerName;

    @Column(name = "biller_service_id", nullable = false, updatable = false)
    private String billerServiceId;

    @Column(name = "service_name", length = 120)
    private String serviceName;

    @Column(name = "bill_inquiry_id")
    private String billInquiryId;

    @Column(name = "customer_inputs", length = 4000)
    private String customerInputs;

    @Column(name = "request_fingerprint", length = 64)
    private String requestFingerprint;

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

    @Column(name = "biller_reference", length = 120)
    private String billerReference;

    @Column(name = "biller_response_code", length = 120)
    private String billerResponseCode;

    @Column(name = "biller_response_message", length = 500)
    private String billerResponseMessage;

    @Column(name = "retry_count", nullable = false)
    private int retryCount;

    @Column(name = "next_retry_at")
    private LocalDateTime nextRetryAt;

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
        this(customerId, agentId, null, billerId, null, billerServiceId, null, billInquiryId,
                principalAmount, serviceFee, totalAmount, currency, idempotencyKey, null, null);
    }

    public Payment(String customerId, String agentId, String walletId, String billerId,
                   String billerName, String billerServiceId, String serviceName,
                   String billInquiryId, BigDecimal principalAmount, BigDecimal serviceFee,
                   BigDecimal totalAmount, String currency, String idempotencyKey,
                   String customerInputs, String requestFingerprint) {
        this.paymentId = UUID.randomUUID().toString();
        this.reference = UUID.randomUUID().toString();
        this.customerId = requireText(customerId, "customerId");
        this.agentId = agentId;
        this.walletId = walletId;
        this.billerId = requireText(billerId, "billerId");
        this.billerName = billerName;
        this.billerServiceId = requireText(billerServiceId, "billerServiceId");
        this.serviceName = serviceName;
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
        this.customerInputs = customerInputs;
        this.requestFingerprint = requestFingerprint;
        this.retryCount = 0;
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

    public void recordBillerResponse(String billerReference, String code, String message) {
        this.billerReference = truncate(billerReference, 120);
        this.billerResponseCode = truncate(code, 120);
        this.billerResponseMessage = truncate(message, 500);
    }

    /** Schedules the next UNKNOWN re-query; the attempt counter advances with each scheduling. */
    public void markRetryScheduled(LocalDateTime nextRetryAt) {
        this.retryCount = this.retryCount + 1;
        this.nextRetryAt = nextRetryAt;
    }

    public void clearNextRetry() {
        this.nextRetryAt = null;
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(trimmed.length(), maxLength));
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
    public String getWalletId() { return walletId; }
    public String getBillerId() { return billerId; }
    public String getBillerName() { return billerName; }
    public String getBillerServiceId() { return billerServiceId; }
    public String getServiceName() { return serviceName; }
    public String getBillInquiryId() { return billInquiryId; }
    public String getCustomerInputs() { return customerInputs; }
    public String getRequestFingerprint() { return requestFingerprint; }
    public PaymentStatus getState() { return state; }
    public BigDecimal getPrincipalAmount() { return principalAmount; }
    public BigDecimal getServiceFee() { return serviceFee; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public String getCurrency() { return currency; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getFailureReason() { return failureReason; }
    public String getBillerReference() { return billerReference; }
    public String getBillerResponseCode() { return billerResponseCode; }
    public String getBillerResponseMessage() { return billerResponseMessage; }
    public int getRetryCount() { return retryCount; }
    public LocalDateTime getNextRetryAt() { return nextRetryAt; }
    public Long getVersion() { return version; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
