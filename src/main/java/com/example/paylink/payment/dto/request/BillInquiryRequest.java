package com.example.paylink.payment.dto.request;

import jakarta.validation.constraints.NotBlank;
import java.util.Map;

/** Bill inquiry request (FR-8): shows amount, fee and total before paying. */
public record BillInquiryRequest(
        @NotBlank String customerId,
        @NotBlank String billerId,
        @NotBlank String billerServiceId,
        Map<String, String> customerInputs
) {
}
