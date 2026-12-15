package com.example.paylink.payment.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import com.example.paylink.payment.enums.PaymentStatus;

@Entity
@Table(
        name = "payments",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_payment_reference",
                        columnNames = "payment_reference"
                )
        }
)
public class Payment {

    @Id
    @Column(name = "payment_id", nullable = false, updatable = false)
    private String paymentId;

    @Column(name = "payment_reference", nullable = false, unique = true)
    private String reference;    // this is the reference used by the biller (Business key)

    @Column(name = "customer_id", nullable = false)
    private String customerId;

    @Column(name = "agent_id")
    private String agentId;

    @Column(name = "biller_id", nullable = false)
    private String billerId;

    @Column(name = "biller_service_id", nullable = false)
    private String billerServiceId;

    @Column(name = "bill_inquiry_id")
    private String billInquiryId;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false)
    private PaymentStatus state;

    @Column(name = "principal_amount", nullable = false,
            precision = 19, scale = 2)
    private BigDecimal principalAmount;

    @Column(name = "service_fee", nullable = false,
            precision = 19, scale = 2)
    private BigDecimal serviceFee;

    @Column(name = "total_amount", nullable = false,
            precision = 19, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "currency", nullable = false)
    private String currency;

    @Column(name = "failure_reason")
    private String failureReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected Payment() {
        // Required by JPA
    }

    public Payment(
            String customerId,
            String agentId,
            String billerId,
            String billerServiceId,
            String billInquiryId,
            BigDecimal principalAmount,
            BigDecimal serviceFee,
            BigDecimal totalAmount,
            String currency
    ) {
        this.paymentId = UUID.randomUUID().toString();
        this.reference = UUID.randomUUID().toString();

        this.customerId = customerId;
        this.agentId = agentId;
        this.billerId = billerId;
        this.billerServiceId = billerServiceId;
        this.billInquiryId = billInquiryId;

        this.state = PaymentStatus.INITIATED;

        this.principalAmount = principalAmount;
        this.serviceFee = serviceFee;
        this.totalAmount = totalAmount;
        this.currency = currency;
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public String getPaymentId() {
        return paymentId;
    }

    public String getReference() {
        return reference;
    }

    public String getCustomerId() {
        return customerId;
    }

    public String getAgentId() {
        return agentId;
    }

    public String getBillerId() {
        return billerId;
    }

    public String getBillerServiceId() {
        return billerServiceId;
    }

    public String getBillInquiryId() {
        return billInquiryId;
    }

    public PaymentStatus getState() {
        return state;
    }

    public BigDecimal getPrincipalAmount() {
        return principalAmount;
    }

    public BigDecimal getServiceFee() {
        return serviceFee;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void changeState(PaymentStatus newState) {
        this.state = newState;
    }

}
