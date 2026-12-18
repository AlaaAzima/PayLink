package com.example.paylink.payment.service;

import com.example.paylink.payment.dto.request.BillInquiryRequest;
import com.example.paylink.payment.dto.request.CreatePaymentRequest;
import com.example.paylink.payment.dto.response.BillInquiryResponse;
import com.example.paylink.payment.dto.response.PaymentResponse;
import com.example.paylink.payment.dto.response.PaymentTransitionResponse;
import java.util.List;

public interface PaymentService {

    /**
     * Executes the full payment flow: catalog/account/fee validation, fraud checks, wallet hold,
     * biller call (outside any transaction) and result application. Replaying the same customer +
     * idempotency key with the same data returns the original payment; with different data it is
     * rejected.
     */
    PaymentResponse createPayment(CreatePaymentRequest request);

    PaymentResponse getPaymentById(String paymentId);

    PaymentResponse getPaymentByReference(String reference);

    /** Full state-transition history of a payment (FR-20 support search). */
    List<PaymentTransitionResponse> getPaymentHistory(String paymentId);

    /** Quotes amount, fee and total before paying (FR-8). Creates no payment. */
    BillInquiryResponse inquireBill(BillInquiryRequest request);

    /**
     * Applies an asynchronous biller callback (for example TopUpNet) through the same result
     * workflow as a synchronous response. Duplicates on terminal payments are ignored.
     */
    PaymentResponse handleBillerCallback(
            String reference, boolean success, String billerReference, String code, String message);

    /** Re-queries one UNKNOWN payment's status at the biller (never a new charge). */
    PaymentResponse retryUnknownPayment(String reference);

    /** Re-queries every UNKNOWN payment whose next retry time has been reached. */
    void retryDueUnknownPayments();
}
