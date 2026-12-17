package com.example.paylink.payment.integration.fees;

import com.example.paylink.payment.integration.catalog.PaymentCatalogServiceInfo;
import com.example.paylink.FeesAndCommissions.FeeStrategy;
import com.example.paylink.FeesAndCommissions.FixedFeeStrategy;
import com.example.paylink.FeesAndCommissions.PercentageFeeStrategy;
import com.example.paylink.FeesAndCommissions.TieredFeeStrategy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Locale;

/**
 * Adapter behind {@link PaymentFeePort}. It delegates the actual fee amounts to the Fees module
 * strategies (fixed / percentage / tiered) and applies the configured zero-fee promotion and
 * the 40% agent commission split, so Payment Processing never re-implements fee rules and never
 * trusts a client-supplied fee.
 */
@Service
public class PaymentFeeCalculator implements PaymentFeePort {
    private final BigDecimal utilityFee, mobileRate, mobileMinimum, internetThreshold, internetLow, internetHigh;
    private final BigDecimal agentCommissionRate;
    private final boolean promotionEnabled;
    private final String promotionBillerId;
    private final LocalDate promotionStart, promotionEnd;

    public PaymentFeeCalculator(
            @Value("${paylink.fees.utility-fixed:2.50}") BigDecimal utilityFee,
            @Value("${paylink.fees.mobile-rate:0.015}") BigDecimal mobileRate,
            @Value("${paylink.fees.mobile-minimum:1.00}") BigDecimal mobileMinimum,
            @Value("${paylink.fees.internet-threshold:200.00}") BigDecimal internetThreshold,
            @Value("${paylink.fees.internet-low:2.00}") BigDecimal internetLow,
            @Value("${paylink.fees.internet-high:4.00}") BigDecimal internetHigh,
            @Value("${paylink.promotion.enabled:false}") boolean promotionEnabled,
            @Value("${paylink.promotion.biller-id:}") String promotionBillerId,
            @Value("${paylink.promotion.start:2000-01-01}") LocalDate promotionStart,
            @Value("${paylink.promotion.end:2000-01-01}") LocalDate promotionEnd,
            @Value("${paylink.fees.agent-commission-rate:0.40}") BigDecimal agentCommissionRate) {
        this.utilityFee=utilityFee; this.mobileRate=mobileRate; this.mobileMinimum=mobileMinimum;
        this.internetThreshold=internetThreshold; this.internetLow=internetLow; this.internetHigh=internetHigh;
        this.promotionEnabled=promotionEnabled; this.promotionBillerId=promotionBillerId;
        this.promotionStart=promotionStart; this.promotionEnd=promotionEnd;
        this.agentCommissionRate=agentCommissionRate;
    }

    @Override
    public FeeQuote quote(String billerId, PaymentCatalogServiceInfo service, BigDecimal principalAmount) {
        BigDecimal fee = calculate(billerId, service, principalAmount);
        BigDecimal commission = calculateAgentCommission(fee);
        return new FeeQuote(fee, commission, calculatePlatformShare(fee, commission));
    }

    @Override
    public BigDecimal calculateAgentCommission(BigDecimal serviceFee) {
        if (serviceFee == null || serviceFee.signum() < 0) {
            throw new IllegalArgumentException("serviceFee must not be null or negative");
        }
        return money(serviceFee.multiply(agentCommissionRate));
    }

    @Override
    public BigDecimal calculatePlatformShare(BigDecimal serviceFee, BigDecimal agentCommission) {
        if (serviceFee == null || agentCommission == null
                || serviceFee.signum() < 0 || agentCommission.signum() < 0) {
            throw new IllegalArgumentException("Amounts must not be null or negative");
        }
        if (agentCommission.compareTo(serviceFee) > 0) {
            throw new IllegalArgumentException("Agent commission cannot exceed the service fee");
        }
        return money(serviceFee.subtract(agentCommission));
    }

    public BigDecimal calculate(String billerId, PaymentCatalogServiceInfo service, BigDecimal amount) {
        LocalDate today = LocalDate.now();
        if (promotionEnabled && billerId.equals(promotionBillerId)
                && !today.isBefore(promotionStart) && !today.isAfter(promotionEnd)) return money(BigDecimal.ZERO);
        String name = service.serviceName().toLowerCase(Locale.ROOT);
        FeeStrategy strategy;
        if (name.contains("electric") || name.contains("water")) strategy = new FixedFeeStrategy(utilityFee);
        else if (name.contains("mobile") || name.contains("top up") || name.contains("top-up") || name.contains("recharge"))
            strategy = new PercentageFeeStrategy(mobileRate, mobileMinimum);
        else if (name.contains("internet")) strategy = new TieredFeeStrategy(internetThreshold, internetLow, internetHigh);
        else throw new IllegalArgumentException("No fee policy configured for service: " + service.serviceName());
        return money(strategy.calculate(amount));
    }
    private BigDecimal money(BigDecimal value) { return value.setScale(2, RoundingMode.HALF_UP); }
}
