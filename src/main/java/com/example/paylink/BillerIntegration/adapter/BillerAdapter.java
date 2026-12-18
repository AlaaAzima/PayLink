package com.example.paylink.BillerIntegration.adapter;

import com.example.paylink.BillerIntegration.dto.AdapterInquiryResult;
import com.example.paylink.BillerIntegration.dto.AdapterPaymentResult;
import com.example.paylink.BillerIntegration.dto.BillerPaymentRequest;
import java.math.BigDecimal;
import java.util.Map;

public interface BillerAdapter {
    String protocol();
    boolean supports(String billerName);
    AdapterInquiryResult inquire(Map<String, String> inputFields);
    AdapterPaymentResult pay(BillerPaymentRequest request, String callbackUrl);
    AdapterPaymentResult queryPayment(String paymentReference);
}
