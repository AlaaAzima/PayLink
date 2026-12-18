package com.example.paylink.payment.model;

import com.example.paylink.payment.enums.PaymentStatus;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "payment_state_transitions")
public class PaymentStateTransition {
    @Id
    @Column(name = "transition_id", nullable = false, updatable = false, length = 36)
    private String transitionId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false, updatable = false)
    private Payment payment;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_state", length = 30)
    private PaymentStatus fromState;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_state", nullable = false, length = 30)
    private PaymentStatus toState;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "actor_id")
    private String actorId;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private LocalDateTime occurredAt;

    protected PaymentStateTransition() {}

    public PaymentStateTransition(Payment payment, PaymentStatus fromState,
                                  PaymentStatus toState, String reason, String actorId) {
        if (payment == null || toState == null) throw new IllegalArgumentException("payment and toState are required");
        this.transitionId = UUID.randomUUID().toString();
        this.payment = payment;
        this.fromState = fromState;
        this.toState = toState;
        this.reason = reason;
        this.actorId = actorId;
        this.occurredAt = LocalDateTime.now();
    }

    public String getTransitionId() { return transitionId; }
    public Payment getPayment() { return payment; }
    public PaymentStatus getFromState() { return fromState; }
    public PaymentStatus getToState() { return toState; }
    public String getReason() { return reason; }
    public String getActorId() { return actorId; }
    public LocalDateTime getOccurredAt() { return occurredAt; }
}
