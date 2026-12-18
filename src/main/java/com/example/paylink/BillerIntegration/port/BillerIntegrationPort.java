package com.example.paylink.BillerIntegration.port;

import com.example.paylink.BillerIntegration.dto.BillInquiryRequest;
import com.example.paylink.BillerIntegration.dto.BillInquiryResponse;
import com.example.paylink.BillerIntegration.dto.BillerPaymentRequest;
import com.example.paylink.BillerIntegration.dto.BillerPaymentResponse;

/** Stable API for Payment Processing; no adapter or biller-specific details leak through it. */
public interface BillerIntegrationPort {
    BillInquiryResponse inquire(BillInquiryRequest request);
    BillerPaymentResponse submitPayment(BillerPaymentRequest request);
    BillerPaymentResponse queryPayment(String billerId, String paymentReference);
}
