package com.example.paylink.admin.service;

import com.example.paylink.AccountsAndWallet.config.AccountLimitsProperties;
import com.example.paylink.AccountsAndWallet.model.VerificationLevel;
import com.example.paylink.AccountsAndWallet.model.VerificationTier;
import com.example.paylink.AccountsAndWallet.repository.VerificationLevelRepository;
import com.example.paylink.FeesAndCommissions.FeeRule;
import com.example.paylink.FeesAndCommissions.FeeStrategyResolver;
import com.example.paylink.admin.dto.FeeRuleResponse;
import com.example.paylink.admin.dto.LimitsConfigResponse;
import com.example.paylink.admin.dto.PromotionResponse;
import com.example.paylink.admin.dto.UpdateFeeRuleRequest;
import com.example.paylink.admin.dto.UpdateLimitsConfigRequest;
import com.example.paylink.admin.dto.UpdatePromotionRequest;
import com.example.paylink.admin.model.FeeRuleEntity;
import com.example.paylink.admin.model.PromotionEntity;
import com.example.paylink.admin.model.SystemConfigEntity;
import com.example.paylink.admin.repository.FeeRuleRepository;
import com.example.paylink.admin.repository.PromotionRepository;
import com.example.paylink.admin.repository.SystemConfigRepository;
import com.example.paylink.audit.service.AuditLogService;
import com.example.paylink.fraud.config.FraudProperties;
import com.example.paylink.payment.integration.fees.PaymentFeeCalculator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Allows Admin to read and edit fee rules, zero-fee promotions, and transaction/velocity limits
 * without redeploying (FR-24), recording an immutable audit log entry for every change (FR-25).
 */
@Service
public class AdminConfigService {

    private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");
    private static final String PROMOTION_ID = "ACTIVE_PROMOTION";

    private final FeeRuleRepository feeRuleRepository;
    private final PromotionRepository promotionRepository;
    private final SystemConfigRepository systemConfigRepository;
    private final VerificationLevelRepository verificationLevelRepository;
    private final FraudProperties fraudProperties;
    private final AccountLimitsProperties accountLimitsProperties;
    private final AuditLogService auditLogService;
    private final BigDecimal defaultCommissionRate;
    private final FeeStrategyResolver strategyResolver = new FeeStrategyResolver();

    public AdminConfigService(
            FeeRuleRepository feeRuleRepository,
            PromotionRepository promotionRepository,
            SystemConfigRepository systemConfigRepository,
            VerificationLevelRepository verificationLevelRepository,
            FraudProperties fraudProperties,
            AccountLimitsProperties accountLimitsProperties,
            AuditLogService auditLogService,
            @Value("${paylink.fees.agent-commission-rate:0.40}") BigDecimal defaultCommissionRate) {
        this.feeRuleRepository = feeRuleRepository;
        this.promotionRepository = promotionRepository;
        this.systemConfigRepository = systemConfigRepository;
        this.verificationLevelRepository = verificationLevelRepository;
        this.fraudProperties = fraudProperties;
        this.accountLimitsProperties = accountLimitsProperties;
        this.auditLogService = auditLogService;
        this.defaultCommissionRate = defaultCommissionRate;
    }

    @Transactional(readOnly = true)
    public List<FeeRuleResponse> listFeeRules() {
        return feeRuleRepository.findAll().stream().map(this::toFeeResponse).toList();
    }

    @Transactional
    public FeeRuleResponse updateFeeRule(String serviceCategory, UpdateFeeRuleRequest request) {
        String normalizedCategory = serviceCategory.trim().toUpperCase(Locale.ROOT);
        String calculationType = request.calculationType().trim().toUpperCase(Locale.ROOT);
        String admin = normalizeAdmin(request.adminId());

        // Validate through FeesAndCommissions domain resolver before saving.
        strategyResolver.resolve(new FeeRule(
                normalizedCategory,
                calculationType,
                request.fixedAmount(),
                request.percentageRate(),
                request.minimumFee(),
                request.tierThreshold(),
                request.tierAmount()));

        FeeRuleEntity existing = feeRuleRepository.findByServiceCategoryIgnoreCase(normalizedCategory)
                .orElseGet(() -> new FeeRuleEntity(
                        "FEE_" + normalizedCategory,
                        normalizedCategory,
                        calculationType,
                        request.fixedAmount(),
                        request.percentageRate(),
                        request.minimumFee(),
                        request.tierThreshold(),
                        request.tierAmount(),
                        admin,
                        Instant.now()));

        String prev = existing.getCalculationType()
                + " fixed=" + existing.getFixedAmount()
                + " rate=" + existing.getPercentageRate()
                + " min=" + existing.getMinimumFee()
                + " threshold=" + existing.getTierThreshold()
                + " tier=" + existing.getTierAmount();

        existing.update(
                calculationType,
                request.fixedAmount(),
                request.percentageRate(),
                request.minimumFee(),
                request.tierThreshold(),
                request.tierAmount(),
                admin);

        FeeRuleEntity saved = feeRuleRepository.save(existing);
        String next = saved.getCalculationType()
                + " fixed=" + saved.getFixedAmount()
                + " rate=" + saved.getPercentageRate()
                + " min=" + saved.getMinimumFee()
                + " threshold=" + saved.getTierThreshold()
                + " tier=" + saved.getTierAmount();

        auditLogService.record(
                admin, "ADMIN", "FEE_RULE_UPDATED", "FEE_RULE",
                saved.getServiceCategory(), null, prev, next, request.reason());
        return toFeeResponse(saved);
    }

    @Transactional(readOnly = true)
    public PromotionResponse getPromotion() {
        return promotionRepository.findById(PROMOTION_ID)
                .map(this::toPromoResponse)
                .orElseGet(() -> promotionRepository.findFirstByActiveTrueOrderByUpdatedAtDesc()
                        .map(this::toPromoResponse)
                        .orElse(new PromotionResponse(PROMOTION_ID, "", null, null, false, null, null)));
    }

    @Transactional
    public PromotionResponse updatePromotion(UpdatePromotionRequest request) {
        if (request.endDate().isBefore(request.startDate())) {
            throw new IllegalArgumentException("endDate must not be before startDate");
        }
        String admin = normalizeAdmin(request.adminId());
        Instant startAt = request.startDate().atStartOfDay(CAIRO).toInstant();
        Instant endAt = request.endDate().atStartOfDay(CAIRO).toInstant();

        // Ensure only one promotion is active at a time per Brief 2.6.
        promotionRepository.findAll().stream()
                .filter(p -> !PROMOTION_ID.equals(p.getPromotionId()) && p.isActive())
                .forEach(p -> {
                    p.update(p.getBillerId(), p.getStartAt(), p.getEndAt(), false, admin);
                    promotionRepository.save(p);
                });

        PromotionEntity entity = promotionRepository.findById(PROMOTION_ID)
                .orElseGet(() -> new PromotionEntity(
                        PROMOTION_ID, request.billerId().trim(), startAt, endAt,
                        request.active(), admin, Instant.now()));

        String prev = "biller=" + entity.getBillerId() + ", active=" + entity.isActive();
        entity.update(request.billerId().trim(), startAt, endAt, request.active(), admin);
        PromotionEntity saved = promotionRepository.save(entity);
        String next = "biller=" + saved.getBillerId() + ", active=" + saved.isActive()
                + ", dates=" + request.startDate() + ".." + request.endDate();

        auditLogService.record(
                admin, "ADMIN", "PROMOTION_UPDATED", "PROMOTION",
                saved.getBillerId(), null, prev, next, request.reason());
        return toPromoResponse(saved);
    }

    @Transactional(readOnly = true)
    public LimitsConfigResponse getLimits() {
        BigDecimal basicDaily = verificationLevelRepository.findByTier(VerificationTier.BASIC)
                .map(VerificationLevel::getDailyLimit)
                .orElse(accountLimitsProperties.getLimits().getBasicDailyLimit());
        BigDecimal verifiedDaily = verificationLevelRepository.findByTier(VerificationTier.VERIFIED)
                .map(VerificationLevel::getDailyLimit)
                .orElse(accountLimitsProperties.getLimits().getVerifiedDailyLimit());
        BigDecimal commissionRate = systemConfigRepository.findById(PaymentFeeCalculator.CONFIG_AGENT_COMMISSION_RATE)
                .map(c -> new BigDecimal(c.getConfigValue()))
                .orElse(defaultCommissionRate);

        return new LimitsConfigResponse(
                fraudProperties.getSingleLimit().getMinAmount(),
                fraudProperties.getSingleLimit().getMaxAmount(),
                basicDaily,
                verifiedDaily,
                fraudProperties.getVelocity().getMaxAttempts(),
                fraudProperties.getVelocity().getTimeWindow().toSeconds(),
                fraudProperties.getVelocity().getBlockDuration().toMinutes(),
                commissionRate);
    }

    @Transactional
    public LimitsConfigResponse updateLimits(UpdateLimitsConfigRequest request) {
        LimitsConfigResponse previous = getLimits();
        String admin = normalizeAdmin(request.adminId());

        BigDecimal newMin = request.minSingleAmount() != null
                ? scale2(request.minSingleAmount()) : previous.minSingleAmount();
        BigDecimal newMax = request.maxSingleAmount() != null
                ? scale2(request.maxSingleAmount()) : previous.maxSingleAmount();
        if (newMax.compareTo(newMin) < 0) {
            throw new IllegalArgumentException("maxSingleAmount must be >= minSingleAmount");
        }

        BigDecimal newBasic = request.basicDailyLimit() != null
                ? scale2(request.basicDailyLimit()) : previous.basicDailyLimit();
        BigDecimal newVerified = request.verifiedDailyLimit() != null
                ? scale2(request.verifiedDailyLimit()) : previous.verifiedDailyLimit();
        if (newVerified.compareTo(newBasic) < 0) {
            throw new IllegalArgumentException("verifiedDailyLimit must be >= basicDailyLimit");
        }

        int newVelMax = request.velocityMaxAttempts() != null
                ? request.velocityMaxAttempts() : previous.velocityMaxAttempts();
        long newVelWin = request.velocityWindowSeconds() != null
                ? request.velocityWindowSeconds() : previous.velocityWindowSeconds();
        long newVelBlock = request.velocityBlockMinutes() != null
                ? request.velocityBlockMinutes() : previous.velocityBlockMinutes();
        BigDecimal newCommRate = request.agentCommissionRate() != null
                ? request.agentCommissionRate().setScale(2, RoundingMode.HALF_UP) : previous.agentCommissionRate();
        if (newCommRate.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("agentCommissionRate must be <= 1.00");
        }

        // Update FraudProperties + Accounts limits in memory and DB immediately.
        fraudProperties.getSingleLimit().setMinAmount(newMin);
        fraudProperties.getSingleLimit().setMaxAmount(newMax);
        fraudProperties.getVelocity().setMaxAttempts(newVelMax);
        fraudProperties.getVelocity().setTimeWindow(Duration.ofSeconds(newVelWin));
        fraudProperties.getVelocity().setBlockDuration(Duration.ofMinutes(newVelBlock));

        accountLimitsProperties.getLimits().setBasicDailyLimit(newBasic);
        accountLimitsProperties.getLimits().setVerifiedDailyLimit(newVerified);

        updateTierDailyLimit(VerificationTier.BASIC, newBasic);
        updateTierDailyLimit(VerificationTier.VERIFIED, newVerified);

        upsertConfig("paylink.fraud.single-limit.min-amount", newMin.toPlainString(), admin);
        upsertConfig("paylink.fraud.single-limit.max-amount", newMax.toPlainString(), admin);
        upsertConfig("paylink.fraud.velocity.max-attempts", String.valueOf(newVelMax), admin);
        upsertConfig("paylink.fraud.velocity.time-window-seconds", String.valueOf(newVelWin), admin);
        upsertConfig("paylink.fraud.velocity.block-duration-minutes", String.valueOf(newVelBlock), admin);
        upsertConfig(PaymentFeeCalculator.CONFIG_AGENT_COMMISSION_RATE, newCommRate.toPlainString(), admin);

        LimitsConfigResponse updated = getLimits();
        auditLogService.record(
                admin, "ADMIN", "LIMITS_UPDATED", "SYSTEM_LIMITS", "GLOBAL",
                null, previous.toString(), updated.toString(), request.reason());
        return updated;
    }

    private void updateTierDailyLimit(VerificationTier tier, BigDecimal limit) {
        VerificationLevel level = verificationLevelRepository.findByTier(tier)
                .orElseGet(() -> new VerificationLevel(tier, limit));
        level.setDailyLimit(limit);
        verificationLevelRepository.save(level);
    }

    private void upsertConfig(String key, String value, String admin) {
        SystemConfigEntity entity = systemConfigRepository.findById(key)
                .orElseGet(() -> new SystemConfigEntity(key, value, admin, Instant.now()));
        entity.updateValue(value, admin);
        systemConfigRepository.save(entity);
    }

    private FeeRuleResponse toFeeResponse(FeeRuleEntity entity) {
        return new FeeRuleResponse(
                entity.getFeeRuleId(),
                entity.getServiceCategory(),
                entity.getCalculationType(),
                entity.getFixedAmount(),
                entity.getPercentageRate(),
                entity.getMinimumFee(),
                entity.getTierThreshold(),
                entity.getTierAmount(),
                entity.getUpdatedByAdminId(),
                entity.getUpdatedAt());
    }

    private PromotionResponse toPromoResponse(PromotionEntity entity) {
        return new PromotionResponse(
                entity.getPromotionId(),
                entity.getBillerId(),
                entity.getStartAt(),
                entity.getEndAt(),
                entity.isActive(),
                entity.getUpdatedByAdminId(),
                entity.getUpdatedAt());
    }

    private static String normalizeAdmin(String adminId) {
        return (adminId == null || adminId.isBlank()) ? "ADMIN" : adminId.trim();
    }

    private static BigDecimal scale2(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
