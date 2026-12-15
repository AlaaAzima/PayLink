package com.example.paylink.payment.state;
import com.example.paylink.payment.enums.PaymentStatus;
public final class CompletedState implements PaymentState {
    @Override
    public boolean canTransitionTo(PaymentStatus targetState) {
        return false;
    }
}
