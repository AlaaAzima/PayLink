package com.example.paylink.payment.state;
import com.example.paylink.payment.state.PaymentState;
import com.example.paylink.payment.enums.PaymentStatus;
import org.springframework.stereotype.Component;

@Component
public class PaymentStateFactory {

    public PaymentState getState(PaymentStatus status) {

        return switch (status) {

            case INITIATED -> new InitiatedState();

            case FUNDS_HELD -> new FundsHeldState();

            case SENT_TO_BILLER -> new SentToBillerState();

            case UNKNOWN -> new UnknownState();

            case FAILED -> new FailedState();

            case COMPLETED -> new CompletedState();

            case REJECTED -> new RejectedState();

            case REFUNDED -> new RefundedState();
        };
    }
}
