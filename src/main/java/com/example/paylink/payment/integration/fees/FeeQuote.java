package com.example.paylink.payment.integration.fees;

import java.math.BigDecimal;

/**
 * Fee quotation for one payment. {@code serviceFee} is charged to the payer on top of the
 * principal; on completion it is split into {@code agentCommission} (agent-assisted payments
 * only) and {@code platformShare} (PayLink revenue). The two parts always add up to the fee.
 */
public record FeeQuote(
        BigDecimal serviceFee,
        BigDecimal agentCommission,
        BigDecimal platformShare
) {
}
