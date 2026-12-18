package com.example.paylink.BillerIntegration.model;

import com.example.paylink.BillerIntegration.dto.BillerOutcome;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

@Entity
@Table(name = "biller_callback_receipt", uniqueConstraints = @UniqueConstraint(columnNames = "payment_reference"))
public class ProcessedBillerCallback {
    @Id
    @Column(name = "event_id", nullable = false, length = 150)
    private String eventId;
    @Column(name = "payment_reference", nullable = false, length = 100)
    private String paymentReference;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BillerOutcome outcome;
    @Column(length = 500)
    private String reason;
    @Column(nullable = false)
    private Instant receivedAt;
    @Column(nullable = false)
    private boolean forwarded;

    protected ProcessedBillerCallback() { }
    public ProcessedBillerCallback(String eventId, String paymentReference, BillerOutcome outcome, String reason) {
        this.eventId = eventId; this.paymentReference = paymentReference; this.outcome = outcome;
        this.reason = reason; this.receivedAt = Instant.now(); this.forwarded = false;
    }
    public String getEventId() { return eventId; }
    public String getPaymentReference() { return paymentReference; }
    public BillerOutcome getOutcome() { return outcome; }
    public String getReason() { return reason; }
    public Instant getReceivedAt() { return receivedAt; }
    public boolean isForwarded() { return forwarded; }
    public void markForwarded() { this.forwarded = true; }
}
