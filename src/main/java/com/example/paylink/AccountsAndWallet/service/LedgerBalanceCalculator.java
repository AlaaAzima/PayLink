package com.example.paylink.AccountsAndWallet.service;

import com.example.paylink.AccountsAndWallet.model.LedgerEntryType;
import com.example.paylink.AccountsAndWallet.repository.LedgerEntryRepository.EntryTypeTotal;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Pure domain calculator deriving available, held, and total wallet balances from aggregated
 * ledger entry sums using exact EGP decimal arithmetic.
 */
@Component
public class LedgerBalanceCalculator {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    /**
     * Value object holding derived exact decimal balances for a wallet.
     */
    public record DerivedBalances(
            BigDecimal availableBalance,
            BigDecimal heldBalance,
            BigDecimal totalBalance
    ) {
    }

    /**
     * Computes available, held, and total balances from per-type ledger sums.
     */
    public DerivedBalances calculate(List<EntryTypeTotal> totals) {
        Map<LedgerEntryType, BigDecimal> sums = aggregateByType(totals);

        BigDecimal available = ZERO
                .add(sumOf(sums, LedgerEntryType.TOP_UP))
                .add(sumOf(sums, LedgerEntryType.HOLD_RELEASE))
                .add(sumOf(sums, LedgerEntryType.REFUND))
                .add(sumOf(sums, LedgerEntryType.FEE_CREDIT))
                .add(sumOf(sums, LedgerEntryType.COMMISSION_CREDIT))
                .subtract(sumOf(sums, LedgerEntryType.HOLD))
                .subtract(sumOf(sums, LedgerEntryType.COMMISSION_CLAWBACK))
                .subtract(sumOf(sums, LedgerEntryType.FEE_REVERSAL))
                .setScale(2, RoundingMode.HALF_EVEN);

        BigDecimal held = computeHeld(sums);

        BigDecimal total = available.add(held).setScale(2, RoundingMode.HALF_EVEN);
        return new DerivedBalances(available, held, total);
    }

    /**
     * Computes the remaining held balance for a single payment reference from its ledger totals.
     */
    public BigDecimal calculateHeldBalanceForPayment(List<EntryTypeTotal> paymentTotals) {
        return computeHeld(aggregateByType(paymentTotals));
    }

    /**
     * Computes the remaining refundable amount for a completed payment reference as
     * {@code SUM(FINAL_CHARGE) - SUM(REFUND)}.
     */
    public BigDecimal calculateRemainingRefundableForPayment(List<EntryTypeTotal> paymentTotals) {
        Map<LedgerEntryType, BigDecimal> sums = aggregateByType(paymentTotals);
        return ZERO
                .add(sumOf(sums, LedgerEntryType.FINAL_CHARGE))
                .subtract(sumOf(sums, LedgerEntryType.REFUND))
                .setScale(2, RoundingMode.HALF_EVEN);
    }

    private Map<LedgerEntryType, BigDecimal> aggregateByType(List<EntryTypeTotal> totals) {
        Map<LedgerEntryType, BigDecimal> sums = new EnumMap<>(LedgerEntryType.class);
        if (totals != null) {
            for (EntryTypeTotal row : totals) {
                if (row.getEntryType() != null && row.getTotalAmount() != null) {
                    sums.merge(
                            row.getEntryType(),
                            row.getTotalAmount().setScale(2, RoundingMode.HALF_EVEN),
                            BigDecimal::add);
                }
            }
        }
        return sums;
    }

    private BigDecimal computeHeld(Map<LedgerEntryType, BigDecimal> sums) {
        return ZERO
                .add(sumOf(sums, LedgerEntryType.HOLD))
                .subtract(sumOf(sums, LedgerEntryType.FINAL_CHARGE))
                .subtract(sumOf(sums, LedgerEntryType.HOLD_RELEASE))
                .setScale(2, RoundingMode.HALF_EVEN);
    }

    private BigDecimal sumOf(Map<LedgerEntryType, BigDecimal> sums, LedgerEntryType type) {
        return sums.getOrDefault(type, ZERO);
    }
}
