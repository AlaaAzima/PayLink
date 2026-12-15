package com.example.paylink.payment.state;
import com.example.paylink.payment.enums.PaymentStatus;
import com.example.paylink.payment.state.PaymentState;

public class UnknownState implements PaymentState {

    @Override
    public boolean canTransitionTo(PaymentStatus targetState) {
        return targetState == PaymentStatus.COMPLETED
                || targetState == PaymentStatus.FAILED;
    }
}
