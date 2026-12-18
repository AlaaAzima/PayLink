package com.example.paylink.BillerIntegration.service;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;
import com.example.paylink.BillerIntegration.dto.BillerOutcome;
import com.example.paylink.BillerIntegration.dto.TopUpNetCallbackRequest;
import com.example.paylink.BillerIntegration.model.ProcessedBillerCallback;
import com.example.paylink.BillerIntegration.port.PaymentResultPort;
import com.example.paylink.BillerIntegration.repository.PendingBillerRetryRepository;
import com.example.paylink.BillerIntegration.repository.ProcessedBillerCallbackRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TopUpNetCallbackServiceTest {
    @Test void duplicatePaymentCallbackIsForwardedOnlyOnceEvenWithDifferentEventId() {
        ProcessedBillerCallbackRepository repository = mock(ProcessedBillerCallbackRepository.class);
        PendingBillerRetryRepository retryRepository = mock(PendingBillerRetryRepository.class);
        PaymentResultPort port = mock(PaymentResultPort.class);
        var receipt = new ProcessedBillerCallback("EV-1", "PAY-1", BillerOutcome.SUCCESS, "paid");
        when(repository.findFirstByPaymentReference("PAY-1")).thenReturn(Optional.empty(), Optional.of(receipt));
        when(repository.findById("EV-1")).thenReturn(Optional.empty());
        when(repository.saveAndFlush(any())).thenReturn(receipt);
        var service = new TopUpNetCallbackService(repository, retryRepository, port);
        service.accept(new TopUpNetCallbackRequest("EV-1", "PAY-1", "SUCCESS", "paid"));
        var duplicate = service.accept(new TopUpNetCallbackRequest("EV-2", "PAY-1", "SUCCESS", "paid"));
        assertTrue(duplicate.duplicate());
        verify(port, times(1)).onBillerResult("PAY-1", BillerOutcome.SUCCESS, "paid");
    }
}
