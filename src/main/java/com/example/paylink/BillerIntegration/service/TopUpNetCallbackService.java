package com.example.paylink.BillerIntegration.service;

import com.example.paylink.BillerIntegration.dto.BillerOutcome;
import com.example.paylink.BillerIntegration.dto.CallbackResponse;
import com.example.paylink.BillerIntegration.dto.TopUpNetCallbackRequest;
import com.example.paylink.BillerIntegration.exception.BillerIntegrationException;
import com.example.paylink.BillerIntegration.model.ProcessedBillerCallback;
import com.example.paylink.BillerIntegration.port.PaymentResultPort;
import com.example.paylink.BillerIntegration.repository.ProcessedBillerCallbackRepository;
import com.example.paylink.BillerIntegration.repository.PendingBillerRetryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TopUpNetCallbackService {
    private static final Logger LOGGER = LoggerFactory.getLogger(TopUpNetCallbackService.class);
    private final ProcessedBillerCallbackRepository repository;
    private final PendingBillerRetryRepository retryRepository;
    private final PaymentResultPort paymentResultPort;
    public TopUpNetCallbackService(ProcessedBillerCallbackRepository repository,
            PendingBillerRetryRepository retryRepository, PaymentResultPort paymentResultPort) {
        this.repository = repository; this.retryRepository = retryRepository; this.paymentResultPort = paymentResultPort;
    }

    @Transactional
    public CallbackResponse accept(TopUpNetCallbackRequest request) {
        BillerOutcome outcome = switch (request.status().trim().toUpperCase()) {
            case "SUCCESS" -> BillerOutcome.SUCCESS;
            case "FAILED" -> BillerOutcome.FAILED;
            default -> throw new BillerIntegrationException("TopUpNet callback status must be SUCCESS or FAILED");
        };
        ProcessedBillerCallback paymentReceipt = repository.findFirstByPaymentReference(request.paymentReference()).orElse(null);
        if (paymentReceipt != null) {
            if (paymentReceipt.getOutcome() != outcome) {
                throw new BillerIntegrationException("A definitive callback was already recorded for this payment with a different outcome");
            }
            LOGGER.info("Duplicate TopUpNet callback ignored for paymentReference={}", request.paymentReference());
            return new CallbackResponse(request.eventId(), true, true, "Duplicate callback ignored");
        }
        ProcessedBillerCallback receipt = repository.findById(request.eventId()).orElse(null);
        if (receipt == null) {
            receipt = new ProcessedBillerCallback(request.eventId(), request.paymentReference(), outcome, request.reason());
            try { receipt = repository.saveAndFlush(receipt); }
            catch (DataIntegrityViolationException ex) {
                receipt = repository.findById(request.eventId()).orElseThrow(() -> ex);
            }
        } else {
            if (!receipt.getPaymentReference().equals(request.paymentReference()) || receipt.getOutcome() != outcome) {
                throw new BillerIntegrationException("Callback eventId was already used with different callback data");
            }
            if (receipt.isForwarded()) {
                LOGGER.info("Duplicate TopUpNet callback ignored: eventId={}", request.eventId());
                return new CallbackResponse(request.eventId(), true, true, "Duplicate callback ignored");
            }
        }
        paymentResultPort.onBillerResult(receipt.getPaymentReference(), receipt.getOutcome(), receipt.getReason());
        receipt.markForwarded();
        repository.save(receipt);
        retryRepository.findById(receipt.getPaymentReference()).ifPresent(retry -> {
            retry.deactivate();
            retryRepository.save(retry);
        });
        return new CallbackResponse(request.eventId(), true, false, "Callback accepted");
    }
}
