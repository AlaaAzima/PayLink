package com.example.paylink.BillerIntegration.dto;

import java.math.BigDecimal;

public record AdapterInquiryResult(String billerReference, BigDecimal amount, String message) {
}
