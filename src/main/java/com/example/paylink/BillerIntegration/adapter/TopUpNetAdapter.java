package com.example.paylink.BillerIntegration.adapter;

import com.example.paylink.BillerIntegration.config.BillerIntegrationProperties;
import com.example.paylink.BillerIntegration.dto.AdapterInquiryResult;
import com.example.paylink.BillerIntegration.dto.AdapterPaymentResult;
import com.example.paylink.BillerIntegration.dto.BillerPaymentRequest;
import com.example.paylink.BillerIntegration.exception.BillerIntegrationException;
import tools.jackson.databind.ObjectMapper;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class TopUpNetAdapter extends AbstractHttpBillerAdapter {
    public TopUpNetAdapter(BillerIntegrationProperties properties, ObjectMapper mapper) {
        super(properties, mapper, properties.getTopupnet().getBaseUrl());
    }
    @Override public boolean supports(String billerName) { return "TopUpNet".equalsIgnoreCase(billerName); }
    @Override public String protocol() { return "REST/JSON/ASYNC"; }
    @Override public AdapterInquiryResult inquire(Map<String, String> inputFields) {
        throw new BillerIntegrationException("TopUpNet does not support live bill inquiry");
    }
    @Override public AdapterPaymentResult pay(BillerPaymentRequest request, String callbackUrl) {
        try {
            String body = mapper.writeValueAsString(Map.of(
                    "paymentReference", request.paymentReference(), "amount", request.amount(),
                    "phoneNumber", request.inputFields() == null ? "" : request.inputFields().getOrDefault("phoneNumber", ""),
                    "callbackUrl", callbackUrl));
            return paymentResult(json(send("/api/payments", "POST", "application/json", body)));
        } catch (tools.jackson.core.JacksonException ex) {
            throw new BillerIntegrationException("Could not create TopUpNet payment request", ex);
        }
    }
    @Override public AdapterPaymentResult queryPayment(String reference) {
        return paymentResult(json(send("/api/payments/" + reference, "GET", null, null)));
    }
}
