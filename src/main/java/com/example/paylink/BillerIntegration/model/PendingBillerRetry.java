package com.example.paylink.BillerIntegration.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "biller_pending_retry")
public class PendingBillerRetry {
    @Id
    @Column(name = "payment_reference", nullable = false, length = 100)
    private String paymentReference;
    @Column(nullable = false, length = 100)
    private String billerId;
    @Column(nullable = false, length = 100)
    private String serviceId;
    @Column(nullable = false, length = 40)
    private String billerName;
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;
    @Column(nullable = false, length = 4000)
    private String inputFieldsJson;
    @Column(nullable = false)
    private int attemptsMade;
    @Column(nullable = false)
    private Instant nextRetryAt;
    @Column(nullable = false)
    private boolean active;
    @Column(nullable = false)
    private boolean awaitingReconciliation;

    protected PendingBillerRetry() { }
    public PendingBillerRetry(String paymentReference, String billerId, String serviceId, String billerName,
            BigDecimal amount, String inputFieldsJson, Instant nextRetryAt) {
        this.paymentReference = paymentReference; this.billerId = billerId; this.serviceId = serviceId;
        this.billerName = billerName; this.amount = amount; this.inputFieldsJson = inputFieldsJson;
        this.nextRetryAt = nextRetryAt; this.attemptsMade = 0; this.active = true;
        this.awaitingReconciliation = false;
    }
    public String getPaymentReference() { return paymentReference; }
    public String getBillerId() { return billerId; }
    public String getServiceId() { return serviceId; }
    public String getBillerName() { return billerName; }
    public BigDecimal getAmount() { return amount; }
    public String getInputFieldsJson() { return inputFieldsJson; }
    public int getAttemptsMade() { return attemptsMade; }
    public Instant getNextRetryAt() { return nextRetryAt; }
    public boolean isActive() { return active; }
    public boolean isAwaitingReconciliation() { return awaitingReconciliation; }
    public void scheduleNext(Instant next) { this.attemptsMade++; this.nextRetryAt = next; }
    public void defer(Instant next) { this.nextRetryAt = next; }
    public void deactivate() { this.active = false; this.awaitingReconciliation = false; }
    public void markAwaitingReconciliation() { this.active = false; this.awaitingReconciliation = true; }
}
