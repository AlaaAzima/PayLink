package com.example.paylink.BillerIntegration.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;
import com.example.paylink.BillerIntegration.adapter.BillerAdapter;
import com.example.paylink.BillerIntegration.config.BillerIntegrationProperties;
import com.example.paylink.BillerIntegration.dto.AdapterPaymentResult;
import com.example.paylink.BillerIntegration.dto.BillerOutcome;
import com.example.paylink.BillerIntegration.model.PendingBillerRetry;
import com.example.paylink.BillerIntegration.port.PaymentResultPort;
import com.example.paylink.BillerIntegration.repository.PendingBillerRetryRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class BillerRetrySchedulerTest {
    @Test void unknownStatusSchedulesNextConfiguredRetry() {
        PendingBillerRetryRepository repository = mock(PendingBillerRetryRepository.class);
        BillerIntegrationService integration = mock(BillerIntegrationService.class);
        PaymentResultPort resultPort = mock(PaymentResultPort.class);
        BillerAdapter adapter = mock(BillerAdapter.class);
        PendingBillerRetry retry = new PendingBillerRetry("PAY-1", "ELECTROCO", "ELECTRICITY_BILL",
                "ElectroCo", new BigDecimal("350.00"), "{}", Instant.now().minusSeconds(1));
        when(repository.findByActiveTrueAndNextRetryAtLessThanEqual(any())).thenReturn(List.of(retry));
        when(integration.adapterFor("ElectroCo")).thenReturn(adapter);
        when(adapter.queryPayment("PAY-1")).thenReturn(new AdapterPaymentResult(null, BillerOutcome.UNKNOWN, "Still unknown"));
        BillerRetryScheduler scheduler = new BillerRetryScheduler(repository, integration,
                new BillerIntegrationProperties(), resultPort);

        scheduler.retryDuePayments();

        assertEquals(1, retry.getAttemptsMade());
        assertTrue(retry.isActive());
        assertFalse(retry.isAwaitingReconciliation());
        verify(repository).save(retry);
        verifyNoInteractions(resultPort);
    }

    @Test void definitiveResultIsForwardedAndRetryRecordIsDeactivated() {
        PendingBillerRetryRepository repository = mock(PendingBillerRetryRepository.class);
        BillerIntegrationService integration = mock(BillerIntegrationService.class);
        PaymentResultPort resultPort = mock(PaymentResultPort.class);
        BillerAdapter adapter = mock(BillerAdapter.class);
        PendingBillerRetry retry = new PendingBillerRetry("PAY-2", "ELECTROCO", "ELECTRICITY_BILL",
                "ElectroCo", new BigDecimal("350.00"), "{}", Instant.now().minusSeconds(1));
        when(repository.findByActiveTrueAndNextRetryAtLessThanEqual(any())).thenReturn(List.of(retry));
        when(integration.adapterFor("ElectroCo")).thenReturn(adapter);
        when(adapter.queryPayment("PAY-2")).thenReturn(new AdapterPaymentResult("ECO-2", BillerOutcome.SUCCESS, "Paid"));
        BillerRetryScheduler scheduler = new BillerRetryScheduler(repository, integration,
                new BillerIntegrationProperties(), resultPort);

        scheduler.retryDuePayments();

        assertFalse(retry.isActive());
        assertFalse(retry.isAwaitingReconciliation());
        verify(resultPort).onBillerResult("PAY-2", BillerOutcome.SUCCESS, "Paid");
    }
}
