package com.example.paylink.payment.dto.request;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.Map;

/**
 * Create-payment request. {@code serviceFee} is accepted for backward compatibility but always
 * ignored: the fee and total are calculated server-side by Fees and Commissions, and clients
 * can never set payment status, fee or total themselves.
 */
public record CreatePaymentRequest(
    @NotBlank String customerId,
    String agentId,
    @NotBlank String billerId,
    @NotBlank String billerServiceId,
    String billInquiryId,
    @NotNull @DecimalMin(value = "0.01") @Digits(integer = 17, fraction = 2) BigDecimal principalAmount,
    @DecimalMin(value = "0.00") @Digits(integer = 17, fraction = 2) BigDecimal serviceFee,
    @NotBlank @Pattern(regexp = "[A-Za-z]{3}") String currency,
    @NotBlank @Size(max = 100) String idempotencyKey,
    Map<String, String> customerInputs
) {}
