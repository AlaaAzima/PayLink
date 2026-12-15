package com.example.paylink.payment.state;
import com.example.paylink.payment.enums.PaymentStatus;
public final class SentToBillerState implements PaymentState {
    @Override
    public boolean canTransitionTo(PaymentStatus targetState) {
        return targetState == PaymentStatus.COMPLETED || targetState == PaymentStatus.FAILED || targetState == PaymentStatus.UNKNOWN;
    }
}
