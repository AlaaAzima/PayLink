package com.example.paylink.AccountsAndWallet.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.example.paylink.AccountsAndWallet.model.LedgerEntryType;
import com.example.paylink.AccountsAndWallet.repository.LedgerEntryRepository.EntryTypeTotal;
import com.example.paylink.AccountsAndWallet.service.LedgerBalanceCalculator.DerivedBalances;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class LedgerBalanceCalculatorTest {

    private final LedgerBalanceCalculator calculator = new LedgerBalanceCalculator();

    @Test
    void calculateShouldReturnZeroBalancesWhenLedgerIsEmpty() {
        DerivedBalances balances = calculator.calculate(List.of());

        assertEquals(new BigDecimal("0.00"), balances.availableBalance());
        assertEquals(new BigDecimal("0.00"), balances.heldBalance());
        assertEquals(new BigDecimal("0.00"), balances.totalBalance());
    }

    @Test
    void calculateShouldHandleTopUpHoldAndFailedHoldRelease() {
        DerivedBalances balances = calculator.calculate(List.of(
                total(LedgerEntryType.TOP_UP, "500.00"),
                total(LedgerEntryType.HOLD, "352.50"),
                total(LedgerEntryType.HOLD_RELEASE, "352.50")));

        assertEquals(new BigDecimal("500.00"), balances.availableBalance());
        assertEquals(new BigDecimal("0.00"), balances.heldBalance());
        assertEquals(new BigDecimal("500.00"), balances.totalBalance());
    }

    @Test
    void calculateShouldHandleCompletedPaymentThenFr27RefundWithoutNegativeHeldBalance() {
        DerivedBalances balances = calculator.calculate(List.of(
                total(LedgerEntryType.TOP_UP, "500.00"),
                total(LedgerEntryType.HOLD, "352.50"),
                total(LedgerEntryType.FINAL_CHARGE, "352.50"),
                total(LedgerEntryType.REFUND, "352.50")));

        assertEquals(new BigDecimal("500.00"), balances.availableBalance());
        assertEquals(new BigDecimal("0.00"), balances.heldBalance());
        assertEquals(new BigDecimal("500.00"), balances.totalBalance());
    }

    @Test
    void calculateShouldAllowAgentNegativeBalanceAfterCommissionClawback() {
        DerivedBalances balances = calculator.calculate(List.of(
                total(LedgerEntryType.COMMISSION_CREDIT, "1.00"),
                total(LedgerEntryType.COMMISSION_CLAWBACK, "2.50")));

        assertEquals(new BigDecimal("-1.50"), balances.availableBalance());
        assertEquals(new BigDecimal("0.00"), balances.heldBalance());
        assertEquals(new BigDecimal("-1.50"), balances.totalBalance());
    }

    private EntryTypeTotal total(LedgerEntryType type, String amount) {
        return new EntryTypeTotal() {
            @Override
            public LedgerEntryType getEntryType() {
                return type;
            }

            @Override
            public BigDecimal getTotalAmount() {
                return new BigDecimal(amount);
            }
        };
    }
}
