package com.example.paylink.payment.service;

import com.example.paylink.AccountsAndWallet.exception.AccountNotFoundException;
import com.example.paylink.AccountsAndWallet.service.CustomerAccountService;
import com.example.paylink.fraud.config.FraudProperties;
import com.example.paylink.fraud.provider.AccountLimitProvider;
import com.example.paylink.fraud.provider.AccountStatusProvider;
import com.example.paylink.fraud.provider.DailyPaymentProvider;
import com.example.paylink.fraud.provider.VelocityPaymentProvider;
import com.example.paylink.payment.enums.PaymentStatus;
import com.example.paylink.payment.model.PaymentVelocityBlock;
import com.example.paylink.payment.repository.PaymentRepository;
import com.example.paylink.payment.repository.PaymentVelocityBlockRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Payment-owned implementations of the Fraud Checks provider ports. Fraud Checks defines the
 * interfaces and the rules; Payment Processing supplies the payment-derived metrics (today's
 * total, attempts in the velocity window) and persists the temporary velocity block, exactly as
 * the {@link VelocityPaymentProvider} integration contract requires. Keeping the implementations
 * here is also what makes the conditional Fraud beans in {@code FraudModuleConfig} activate.
 */
@Component
public class PaymentFraudMetricsProvider implements
        AccountLimitProvider, AccountStatusProvider, DailyPaymentProvider, VelocityPaymentProvider {

    /** States that consume the daily limit (money committed or still held for the biller). */
    private static final List<PaymentStatus> DAILY_COUNTED_STATES = List.of(
            PaymentStatus.FUNDS_HELD,
            PaymentStatus.SENT_TO_BILLER,
            PaymentStatus.UNKNOWN,
            PaymentStatus.COMPLETED);

    private final PaymentRepository paymentRepository;
    private final PaymentVelocityBlockRepository velocityBlockRepository;
    private final CustomerAccountService customerAccountService;
    private final FraudProperties fraudProperties;

    public PaymentFraudMetricsProvider(
            PaymentRepository paymentRepository,
            PaymentVelocityBlockRepository velocityBlockRepository,
            CustomerAccountService customerAccountService,
            FraudProperties fraudProperties) {
        this.paymentRepository = paymentRepository;
        this.velocityBlockRepository = velocityBlockRepository;
        this.customerAccountService = customerAccountService;
        this.fraudProperties = fraudProperties;
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal getDailyLimit(String accountId) {
        return customerAccountService.getCustomerDailyLimit(accountId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isBlocked(String accountId) {
        boolean accountBlocked;
        try {
            accountBlocked = customerAccountService.isCustomerBlocked(accountId);
        } catch (AccountNotFoundException ex) {
            return true; // fail closed: an unknown account must not pass fraud checks
        }
        return accountBlocked || isTemporarilyBlocked(accountId);
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal getTodayPaymentsTotal(String accountId) {
        LocalDate today = LocalDate.now();
        BigDecimal total = paymentRepository.sumPrincipalForCustomerBetween(
                accountId, DAILY_COUNTED_STATES,
                today.atStartOfDay(), today.plusDays(1).atStartOfDay());
        return total == null ? BigDecimal.ZERO : total;
    }

    @Override
    @Transactional(readOnly = true)
    public int getPaymentCountInLastMinute(String accountId) {
        // Prior attempts only: the in-flight payment is persisted after the fraud check, and
        // every persisted attempt (including REJECTED ones) counts, per the provider contract.
        LocalDateTime since = LocalDateTime.now().minus(fraudProperties.getVelocity().getTimeWindow());
        long count = paymentRepository.countByCustomerIdAndCreatedAtGreaterThanEqual(accountId, since);
        return (int) Math.min(count, Integer.MAX_VALUE);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isTemporarilyBlocked(String accountId) {
        return velocityBlockRepository.findByAccountId(accountId)
                .map(block -> block.isActiveAt(LocalDateTime.now()))
                .orElse(false);
    }

    @Override
    @Transactional
    public void blockAccountForTenMinutes(String accountId) {
        String reason = "Velocity limit exceeded: more than "
                + fraudProperties.getVelocity().getMaxAttempts()
                + " payments in " + fraudProperties.getVelocity().getTimeWindow().toSeconds()
                + " seconds";
        LocalDateTime blockedUntil = LocalDateTime.now().plus(fraudProperties.getVelocity().getBlockDuration());
        PaymentVelocityBlock block = velocityBlockRepository.findByAccountId(accountId)
                .orElseGet(() -> new PaymentVelocityBlock(accountId, blockedUntil, reason));
        block.extendUntil(blockedUntil, reason);
        velocityBlockRepository.save(block);
    }
}
