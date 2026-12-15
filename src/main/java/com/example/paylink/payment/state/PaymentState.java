package com.example.paylink.payment.state;

import com.example.paylink.payment.enums.PaymentStatus;

public interface PaymentState {

    boolean canTransitionTo(PaymentStatus targetState);
}

