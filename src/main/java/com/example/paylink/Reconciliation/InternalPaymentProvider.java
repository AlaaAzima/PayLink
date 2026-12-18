package com.example.paylink.Reconciliation;

import java.time.LocalDate;
import java.util.List;

public interface InternalPaymentProvider {

    List<InternalPayment> findByBillerAndDay(String billerId, LocalDate day);
}