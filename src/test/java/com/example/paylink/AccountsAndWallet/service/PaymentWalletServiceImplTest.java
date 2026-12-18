package com.example.paylink.AccountsAndWallet.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.paylink.AccountsAndWallet.dto.LedgerEntryResponse;
import com.example.paylink.AccountsAndWallet.dto.WalletBalanceResponse;
import com.example.paylink.AccountsAndWallet.exception.InvalidLedgerOperationException;
import com.example.paylink.AccountsAndWallet.model.LedgerEntryType;
import com.example.paylink.AccountsAndWallet.model.WalletOwnerType;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentWalletServiceImplTest {

    @Mock
    private WalletLedgerService walletLedgerService;

    private PaymentWalletServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PaymentWalletServiceImpl(walletLedgerService);
    }

    @Test
    void hasAvailableFundsShouldCompareExactAvailableBalance() {
        when(walletLedgerService.getWalletBalance("w-1"))
                .thenReturn(new WalletBalanceResponse(
                        "w-1",
                        WalletOwnerType.CUSTOMER,
                        "c-1",
                        "EGP",
                        new BigDecimal("352.50"),
                        new BigDecimal("0.00"),
                        new BigDecimal("352.50"),
                        Instant.now()));

        assertTrue(service.hasAvailableFunds("w-1", new BigDecimal("352.50")));
        assertFalse(service.hasAvailableFunds("w-1", new BigDecimal("352.51")));
    }

    @Test
    void releaseHoldShouldRejectUnknownPaymentStatus() {
        assertThrows(
                InvalidLedgerOperationException.class,
                () -> service.releaseHold(
                        "w-1",
                        new BigDecimal("352.50"),
                        "EGP",
                        "pay-1",
                        "PAY-1",
                        "REL:PAY-1",
                        "UNKNOWN",
                        "Premature release"));

        verify(walletLedgerService, never())
                .releaseHold(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void releaseHoldShouldDelegateWhenPaymentStatusIsFailed() {
        LedgerEntryResponse expected = new LedgerEntryResponse(
                "e-1",
                "w-1",
                LedgerEntryType.HOLD_RELEASE,
                new BigDecimal("352.50"),
                "EGP",
                "pay-1",
                "PAY-1",
                "REL:PAY-1",
                "Failed biller release",
                Instant.now());
        when(walletLedgerService.releaseHold(
                "w-1",
                new BigDecimal("352.50"),
                "EGP",
                "pay-1",
                "PAY-1",
                "REL:PAY-1",
                "Failed biller release"))
                .thenReturn(expected);

        LedgerEntryResponse actual = service.releaseHold(
                "w-1",
                new BigDecimal("352.50"),
                "EGP",
                "pay-1",
                "PAY-1",
                "REL:PAY-1",
                "FAILED",
                "Failed biller release");

        assertEquals(expected.entryId(), actual.entryId());
    }

    @Test
    void refundCompletedPaymentShouldRejectNonCompletedStatus() {
        assertThrows(
                InvalidLedgerOperationException.class,
                () -> service.refundCompletedPayment(
                        "w-1",
                        new BigDecimal("352.50"),
                        "EGP",
                        "pay-1",
                        "PAY-1",
                        "REF:PAY-1",
                        "UNKNOWN",
                        "Invalid refund"));

        verify(walletLedgerService, never())
                .refundCompletedPayment(any(), any(), any(), any(), any(), any(), any());
    }
}
