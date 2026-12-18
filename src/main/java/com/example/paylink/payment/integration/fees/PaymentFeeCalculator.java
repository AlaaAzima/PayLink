package com.example.paylink.payment.integration.fees;

import com.example.paylink.FeesAndCommissions.CommissionCalculator;
import com.example.paylink.FeesAndCommissions.FeeProperties;
import com.example.paylink.FeesAndCommissions.FeeRule;
import com.example.paylink.FeesAndCommissions.FeeStrategy;
import com.example.paylink.FeesAndCommissions.FeeStrategyResolver;
import com.example.paylink.FeesAndCommissions.FixedFeeStrategy;
import com.example.paylink.FeesAndCommissions.PercentageFeeStrategy;
import com.example.paylink.FeesAndCommissions.Promotion;
import com.example.paylink.FeesAndCommissions.PromotionPolicy;
import com.example.paylink.FeesAndCommissions.TieredFeeStrategy;
import com.example.paylink.admin.model.FeeRuleEntity;
import com.example.paylink.admin.model.PromotionEntity;
import com.example.paylink.admin.repository.FeeRuleRepository;
import com.example.paylink.admin.repository.PromotionRepository;
import com.example.paylink.admin.repository.SystemConfigRepository;
import com.example.paylink.payment.integration.catalog.PaymentCatalogServiceInfo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Adapter behind {@link PaymentFeePort}. Delegates fee calculation to {@code FeesAndCommissions}
 * strategies, promotions, and commission rules, reading admin-editable database rules (FR-24)
 * when available and falling back to configured {@link FeeProperties} / defaults.
 */
@Service
public class PaymentFeeCalculator implements PaymentFeePort {

    public static final String CONFIG_AGENT_COMMISSION_RATE = "paylink.fees.agent-commission-rate";

    private final BigDecimal utilityFee;
    private final BigDecimal mobileRate;
    private final BigDecimal mobileMinimum;
    private final BigDecimal internetThreshold;
    private final BigDecimal internetLow;
    private final BigDecimal internetHigh;
    private final BigDecimal agentCommissionRate;
    private final boolean promotionEnabled;
    private final String promotionBillerId;
    private final LocalDate promotionStart;
    private final LocalDate promotionEnd;

    private final FeeRuleRepository feeRuleRepository;
    private final PromotionRepository promotionRepository;
    private final SystemConfigRepository systemConfigRepository;
    private final FeeProperties feeProperties;
    private final FeeStrategyResolver strategyResolver = new FeeStrategyResolver();
    private final PromotionPolicy promotionPolicy = new PromotionPolicy();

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
        this(utilityFee, mobileRate, mobileMinimum, internetThreshold, internetLow, internetHigh,
                promotionEnabled, promotionBillerId, promotionStart, promotionEnd, agentCommissionRate,
                null, null, null, null);
    }

    @Autowired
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
            @Value("${paylink.fees.agent-commission-rate:0.40}") BigDecimal agentCommissionRate,
            FeeRuleRepository feeRuleRepository,
            PromotionRepository promotionRepository,
            SystemConfigRepository systemConfigRepository,
            @Autowired(required = false) FeeProperties feeProperties) {
        this.utilityFee = utilityFee;
        this.mobileRate = mobileRate;
        this.mobileMinimum = mobileMinimum;
        this.internetThreshold = internetThreshold;
        this.internetLow = internetLow;
        this.internetHigh = internetHigh;
        this.promotionEnabled = promotionEnabled;
        this.promotionBillerId = promotionBillerId;
        this.promotionStart = promotionStart;
        this.promotionEnd = promotionEnd;
        this.agentCommissionRate = (feeProperties != null && feeProperties.getCommissionRate() != null)
                ? feeProperties.getCommissionRate()
                : agentCommissionRate;
        this.feeRuleRepository = feeRuleRepository;
        this.promotionRepository = promotionRepository;
        this.systemConfigRepository = systemConfigRepository;
        this.feeProperties = feeProperties;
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
        BigDecimal rate = resolveCommissionRate();
        return new CommissionCalculator(rate)
                .calculate(serviceFee)
                .orElse(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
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
        if (isPromotionActiveForBiller(billerId)) {
            return money(BigDecimal.ZERO);
        }

        if (feeRuleRepository != null) {
            Optional<FeeRuleEntity> ruleEntity = findFeeRule(service);
            if (ruleEntity.isPresent()) {
                FeeRuleEntity entity = ruleEntity.get();
                FeeRule domainRule = new FeeRule(
                        entity.getFeeRuleId(),
                        entity.getCalculationType(),
                        entity.getFixedAmount(),
                        entity.getPercentageRate(),
                        entity.getMinimumFee(),
                        entity.getTierThreshold(),
                        entity.getTierAmount());
                FeeStrategy strategy = strategyResolver.resolve(domainRule);
                return money(strategy.calculate(amount));
            }
        }

        String name = service.serviceName().toLowerCase(Locale.ROOT);
        FeeStrategy strategy;
        if (name.contains("electric") || name.contains("water")) {
            strategy = new FixedFeeStrategy(utilityFee);
        } else if (name.contains("mobile") || name.contains("top up")
                || name.contains("top-up") || name.contains("recharge")) {
            strategy = new PercentageFeeStrategy(mobileRate, mobileMinimum);
        } else if (name.contains("internet")) {
            strategy = new TieredFeeStrategy(internetThreshold, internetLow, internetHigh);
        } else {
            throw new IllegalArgumentException("No fee policy configured for service: " + service.serviceName());
        }
        return money(strategy.calculate(amount));
    }

    private boolean isPromotionActiveForBiller(String billerId) {
        if (billerId == null || billerId.isBlank()) {
            return false;
        }
        if (promotionRepository != null) {
            Optional<PromotionEntity> dbPromo = promotionRepository.findByBillerIdIgnoreCaseAndActiveTrue(billerId.trim());
            if (dbPromo.isPresent()) {
                PromotionEntity p = dbPromo.get();
                Promotion promo = new Promotion(p.getPromotionId(), p.getBillerId(), p.getStartAt(), p.getEndAt(), p.isActive());
                return promotionPolicy.isActive(promo, Instant.now());
            }
        }
        if (feeProperties != null && feeProperties.getPromotion() != null) {
            FeeProperties.PromotionSettings s = feeProperties.getPromotion();
            if (s.getBillerId() != null && s.getBillerId().equalsIgnoreCase(billerId.trim()) && s.isActive()) {
                Promotion promo = new Promotion("PROP-PROMO", s.getBillerId(), s.getStartAt(), s.getEndAt(), s.isActive());
                return promotionPolicy.isActive(promo, Instant.now());
            }
        }
        LocalDate today = LocalDate.now();
        return promotionEnabled && billerId.equalsIgnoreCase(promotionBillerId)
                && !today.isBefore(promotionStart) && !today.isAfter(promotionEnd);
    }

    private Optional<FeeRuleEntity> findFeeRule(PaymentCatalogServiceInfo service) {
        if (service.serviceId() != null) {
            Optional<FeeRuleEntity> byServiceId = feeRuleRepository.findByServiceCategoryIgnoreCase(service.serviceId());
            if (byServiceId.isPresent()) {
                return byServiceId;
            }
        }
        String category = resolveCategory(service.serviceName());
        return category == null ? Optional.empty() : feeRuleRepository.findByServiceCategoryIgnoreCase(category);
    }

    public static String resolveCategory(String serviceName) {
        if (serviceName == null) {
            return null;
        }
        String name = serviceName.toLowerCase(Locale.ROOT);
        if (name.contains("electric")) {
            return "ELECTRICITY";
        }
        if (name.contains("water")) {
            return "WATER";
        }
        if (name.contains("mobile") || name.contains("top up") || name.contains("top-up") || name.contains("recharge")) {
            return "MOBILE_TOPUP";
        }
        if (name.contains("internet")) {
            return "INTERNET";
        }
        return null;
    }

    private BigDecimal resolveCommissionRate() {
        if (systemConfigRepository != null) {
            return systemConfigRepository.findById(CONFIG_AGENT_COMMISSION_RATE)
                    .map(cfg -> new BigDecimal(cfg.getConfigValue()))
                    .orElse(agentCommissionRate);
        }
        return agentCommissionRate;
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
