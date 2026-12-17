package com.example.paylink.payment.controller;

import com.example.paylink.payment.dto.request.BillInquiryRequest;
import com.example.paylink.payment.dto.request.CreatePaymentRequest;
import com.example.paylink.payment.dto.response.BillInquiryResponse;
import com.example.paylink.payment.dto.response.PaymentResponse;
import com.example.paylink.payment.dto.response.PaymentTransitionResponse;
import com.example.paylink.payment.service.PaymentService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {
    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) { this.paymentService = paymentService; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse createPayment(@Valid @RequestBody CreatePaymentRequest request) {
        return paymentService.createPayment(request);
    }

    @PostMapping("/inquiry")
    public BillInquiryResponse inquireBill(@Valid @RequestBody BillInquiryRequest request) {
        return paymentService.inquireBill(request);
    }

    @GetMapping("/{paymentId}")
    public PaymentResponse getPayment(@PathVariable String paymentId) {
        return paymentService.getPaymentById(paymentId);
    }

    @GetMapping("/reference/{reference}")
    public PaymentResponse getPaymentByReference(@PathVariable String reference) {
        return paymentService.getPaymentByReference(reference);
    }

    @GetMapping("/{paymentId}/transitions")
    public List<PaymentTransitionResponse> getPaymentHistory(@PathVariable String paymentId) {
        return paymentService.getPaymentHistory(paymentId);
    }

    /**
     * Generic biller-result callback entry point. Biller Integration adapters (or the mock
     * server) call this contract; it deliberately exposes no biller-specific protocol fields.
     */
    @PostMapping("/reference/{reference}/biller-callback")
    public PaymentResponse handleBillerCallback(@PathVariable String reference,
                                                @RequestParam boolean success,
                                                @RequestParam(required = false) String billerReference,
                                                @RequestParam(required = false) String code,
                                                @RequestParam(required = false) String message) {
        return paymentService.handleBillerCallback(reference, success, billerReference, code, message);
    }

    @PostMapping("/reference/{reference}/retry-unknown")
    public PaymentResponse retryUnknown(@PathVariable String reference) {
        return paymentService.retryUnknownPayment(reference);
    }
}
