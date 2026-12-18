package com.example.paylink.support.controller;

import com.example.paylink.support.dto.CreateRefundRequest;
import com.example.paylink.support.dto.RefundRequestResponse;
import com.example.paylink.support.service.RefundService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Customer refund request endpoint (FR-27).
 */
@RestController
@RequestMapping("/api/payments")
public class RefundController {

    private final RefundService refundService;

    public RefundController(RefundService refundService) {
        this.refundService = refundService;
    }

    @PostMapping("/{paymentId}/refund-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public RefundRequestResponse requestRefund(
            @PathVariable String paymentId,
            @Valid @RequestBody CreateRefundRequest request) {
        return refundService.requestRefund(paymentId, request);
    }
}
