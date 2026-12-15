package com.example.paylink.payment.state;
import com.example.paylink.payment.enums.PaymentStatus;

public class InitiatedState implements PaymentState {

    @Override
    public boolean canTransitionTo(PaymentStatus targetState) {
        return targetState == PaymentStatus.FUNDS_HELD
                || targetState == PaymentStatus.REJECTED;
    }
}
