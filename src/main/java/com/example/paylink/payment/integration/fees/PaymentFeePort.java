package com.example.paylink.payment.integration.fees;

import com.example.paylink.payment.integration.catalog.PaymentCatalogServiceInfo;
import java.math.BigDecimal;

/**
 * Public port from Payment Processing to Fees and Commissions.
 *
 * <p>Payment Processing calls this port for the service fee and its split; it never trusts a fee
 * sent by the client and never re-implements fee strategies. The current adapter
 * ({@code PaymentFeeCalculator}) delegates to the strategy implementations of the Fees module.
 * When that module ships its own calculation service, it only has to provide this port.
 */
public interface PaymentFeePort {

    /** Quotes the service fee for a principal amount and its agent-commission split. */
    FeeQuote quote(String billerId, PaymentCatalogServiceInfo service, BigDecimal principalAmount);

    /** Agent commission: 40% of the service fee, credited only after completion (FR-17). */
    BigDecimal calculateAgentCommission(BigDecimal serviceFee);

    /** Platform share: the remainder of the fee after the agent commission. */
    BigDecimal calculatePlatformShare(BigDecimal serviceFee, BigDecimal agentCommission);
}
