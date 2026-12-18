package com.example.paylink.admin.service;

import com.example.paylink.admin.dto.DailyTotalsResponse;
import com.example.paylink.admin.dto.DailyTotalsResponse.BillerDailySummary;
import com.example.paylink.payment.enums.PaymentStatus;
import com.example.paylink.payment.integration.fees.PaymentFeePort;
import com.example.paylink.payment.model.Payment;
import com.example.paylink.payment.repository.PaymentRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Generates Admin daily operational totals: payments, fees earned, commissions paid, and
 * failures per biller (FR-28).
 */
@Service
public class AdminReportService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final PaymentRepository paymentRepository;
    private final PaymentFeePort feePort;

    public AdminReportService(PaymentRepository paymentRepository, PaymentFeePort feePort) {
        this.paymentRepository = paymentRepository;
        this.feePort = feePort;
    }

    @Transactional(readOnly = true)
    public DailyTotalsResponse getDailyTotals(LocalDate date) {
        LocalDate target = date == null ? LocalDate.now() : date;
        LocalDateTime start = target.atStartOfDay();
        LocalDateTime end = target.plusDays(1).atStartOfDay();

        List<Payment> payments = paymentRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(start, end);

        long completed = 0;
        long failed = 0;
        long unknown = 0;
        long rejected = 0;
        long refunded = 0;
        BigDecimal volume = ZERO;
        BigDecimal fees = ZERO;
        BigDecimal commissions = ZERO;

        Map<String, BillerAccumulator> byBiller = new LinkedHashMap<>();

        for (Payment p : payments) {
            String billerId = p.getBillerId();
            String billerName = p.getBillerName() != null ? p.getBillerName() : billerId;
            BillerAccumulator acc = byBiller.computeIfAbsent(billerId, k -> new BillerAccumulator(billerId, billerName));
            acc.total++;

            PaymentStatus state = p.getState();
            if (state == PaymentStatus.COMPLETED) {
                completed++;
                acc.completed++;
                BigDecimal principal = scale(p.getPrincipalAmount());
                BigDecimal fee = scale(p.getServiceFee());
                BigDecimal comm = (p.getAgentId() != null && fee.compareTo(ZERO) > 0)
                        ? scale(feePort.calculateAgentCommission(fee))
                        : ZERO;
                volume = volume.add(principal);
                fees = fees.add(fee);
                commissions = commissions.add(comm);
                acc.volume = acc.volume.add(principal);
                acc.fees = acc.fees.add(fee);
                acc.commissions = acc.commissions.add(comm);
            } else if (state == PaymentStatus.FAILED) {
                failed++;
                acc.failed++;
            } else if (state == PaymentStatus.UNKNOWN) {
                unknown++;
                acc.unknown++;
            } else if (state == PaymentStatus.REJECTED) {
                rejected++;
                acc.rejected++;
            } else if (state == PaymentStatus.REFUNDED) {
                refunded++;
                acc.refunded++;
            }
        }

        List<BillerDailySummary> breakdown = byBiller.values().stream()
                .map(BillerAccumulator::toSummary)
                .toList();

        return new DailyTotalsResponse(
                target,
                payments.size(),
                completed,
                failed,
                unknown,
                rejected,
                refunded,
                scale(volume),
                scale(fees),
                scale(commissions),
                breakdown);
    }

    private static BigDecimal scale(BigDecimal value) {
        return (value == null ? ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private static final class BillerAccumulator {
        final String billerId;
        final String billerName;
        long total;
        long completed;
        long failed;
        long unknown;
        long rejected;
        long refunded;
        BigDecimal volume = ZERO;
        BigDecimal fees = ZERO;
        BigDecimal commissions = ZERO;

        BillerAccumulator(String billerId, String billerName) {
            this.billerId = billerId;
            this.billerName = billerName;
        }

        BillerDailySummary toSummary() {
            return new BillerDailySummary(
                    billerId, billerName, total, completed, failed, unknown, rejected, refunded,
                    scale(volume), scale(fees), scale(commissions));
        }
    }
}
