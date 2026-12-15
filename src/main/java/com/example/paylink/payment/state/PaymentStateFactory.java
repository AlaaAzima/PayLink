package com.example.paylink.payment.state;

import com.example.paylink.payment.enums.PaymentStatus;
import org.springframework.stereotype.Component;

@Component
public class PaymentStateFactory {
    public PaymentState getState(PaymentStatus status) {
        if (status == null) throw new IllegalArgumentException("Payment status is required");
        return switch (status) {
            case INITIATED -> new InitiatedState();
            case FUNDS_HELD -> new FundsHeldState();
            case SENT_TO_BILLER -> new SentToBillerState();
            case COMPLETED -> new CompletedState();
            case REJECTED -> new RejectedState();
            case FAILED -> new FailedState();
            case UNKNOWN -> new UnknownState();
            case REFUNDED -> new RefundedState();
        };
    }
}
