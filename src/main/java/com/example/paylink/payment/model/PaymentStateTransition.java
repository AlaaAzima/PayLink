package com.example.paylink.payment.model;


import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;
import com.example.paylink.payment.enums.PaymentStatus;

@Entity
@Table(name = "payment_state_transitions")
public class PaymentStateTransition {

    @Id
    @Column(name = "transition_id", nullable = false, updatable = false)
    private String transitionId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false)
    private Payment payment;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_state", nullable = false)
    private PaymentStatus fromState;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_state", nullable = false)
    private PaymentStatus toState;

    @Column(name = "reason")
    private String reason;

    @Column(name = "actor_id")
    private String actorId;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    protected PaymentStateTransition() {
        // Required by JPA
    }

    public PaymentStateTransition(
            Payment payment,
            PaymentStatus fromState,
            PaymentStatus toState,
            String reason,
            String actorId
    ) {
        this.transitionId = UUID.randomUUID().toString();
        this.payment = payment;
        this.fromState = fromState;
        this.toState = toState;
        this.reason = reason;
        this.actorId = actorId;
        this.occurredAt = LocalDateTime.now();
    }

    public String getTransitionId() {
        return transitionId;
    }

    public Payment getPayment() {
        return payment;
    }

    public PaymentStatus getFromState() {
        return fromState;
    }

    public PaymentStatus getToState() {
        return toState;
    }

    public String getReason() {
        return reason;
    }

    public String getActorId() {
        return actorId;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }
}
