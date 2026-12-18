package com.example.paylink.BillerIntegration.controller;

import com.example.paylink.BillerIntegration.dto.BillInquiryRequest;
import com.example.paylink.BillerIntegration.dto.BillInquiryResponse;
import com.example.paylink.BillerIntegration.dto.BillerPaymentRequest;
import com.example.paylink.BillerIntegration.dto.BillerPaymentResponse;
import com.example.paylink.BillerIntegration.port.BillerIntegrationPort;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/biller-integration")
public class BillerIntegrationController {
    private final BillerIntegrationPort integrationPort;
    public BillerIntegrationController(BillerIntegrationPort integrationPort) { this.integrationPort = integrationPort; }

    @PostMapping("/inquiries")
    public ResponseEntity<BillInquiryResponse> inquire(@Valid @RequestBody BillInquiryRequest request) {
        return ResponseEntity.ok(integrationPort.inquire(request));
    }

    @PostMapping("/payments")
    public ResponseEntity<BillerPaymentResponse> pay(@Valid @RequestBody BillerPaymentRequest request) {
        return ResponseEntity.ok(integrationPort.submitPayment(request));
    }
}
