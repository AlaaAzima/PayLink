package com.example.paylink.BillerIntegration.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.Map;

public record BillInquiryRequest(
        @NotBlank String billerId,
        @NotBlank String serviceId,
        Map<String, String> inputFields) {
}
