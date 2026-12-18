package com.example.paylink.payment.integration.biller;

import com.example.paylink.BillerIntegration.dto.BillInquiryRequest;
import com.example.paylink.BillerIntegration.dto.BillInquiryResponse;
import com.example.paylink.BillerIntegration.dto.BillerOutcome;
import com.example.paylink.BillerIntegration.dto.BillerPaymentResponse;
import com.example.paylink.BillerIntegration.exception.BillerIntegrationException;
import com.example.paylink.BillerIntegration.exception.BillerValidationException;
import com.example.paylink.BillerIntegration.port.BillerIntegrationPort;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Adapter bridging Payment Processing's {@link BillerPaymentPort} to the Biller Integration
 * module's {@link BillerIntegrationPort}.
 */
@Component
public class BillerIntegrationPaymentAdapter implements BillerPaymentPort {

    private final BillerIntegrationPort billerIntegrationPort;

    public BillerIntegrationPaymentAdapter(BillerIntegrationPort billerIntegrationPort) {
        this.billerIntegrationPort = billerIntegrationPort;
    }

    @Override
    public BillerPaymentResult pay(BillerPaymentRequest request) {
        try {
            var integrationRequest = new com.example.paylink.BillerIntegration.dto.BillerPaymentRequest(
                    request.billerId(),
                    request.billerServiceId(),
                    request.paymentReference(),
                    request.principalAmount(),
                    request.customerInputs());
            return toPaymentResult(billerIntegrationPort.submitPayment(integrationRequest));
        } catch (BillerValidationException ex) {
            return BillerPaymentResult.failed(null, "BILLER_VALIDATION", ex.getMessage());
        } catch (BillerIntegrationException ex) {
            return BillerPaymentResult.timeout(null, "BILLER_ERROR", ex.getMessage());
        }
    }

    @Override
    public BillerPaymentResult queryStatus(BillerPaymentRequest request) {
        try {
            return toPaymentResult(billerIntegrationPort.queryPayment(
                    request.billerId(), request.paymentReference()));
        } catch (BillerValidationException ex) {
            return BillerPaymentResult.failed(null, "BILLER_VALIDATION", ex.getMessage());
        } catch (BillerIntegrationException ex) {
            return BillerPaymentResult.timeout(null, "BILLER_ERROR", ex.getMessage());
        }
    }

    @Override
    public BillerInquiryResult inquire(
            String billerId, String billerServiceId, Map<String, String> customerInputs) {
        try {
            BillInquiryResponse response = billerIntegrationPort.inquire(
                    new BillInquiryRequest(billerId, billerServiceId, customerInputs));
            return new BillerInquiryResult(
                    response.principalAmount(),
                    response.currency(),
                    response.billerReference(),
                    response.message(),
                    true);
        } catch (BillerValidationException ex) {
            String message = ex.getMessage();
            if (message != null && message.toLowerCase().contains("does not support live inquiry")) {
                return new BillerInquiryResult(null, "EGP", null, message, false);
            }
            throw new IllegalArgumentException(message, ex);
        }
    }

    private static BillerPaymentResult toPaymentResult(BillerPaymentResponse response) {
        BillerOutcome outcome = response.outcome() == null ? BillerOutcome.UNKNOWN : response.outcome();
        return switch (outcome) {
            case SUCCESS -> BillerPaymentResult.completed(
                    response.billerReference(), "BILLER_OK", response.message());
            case FAILED -> BillerPaymentResult.failed(
                    response.billerReference(), "BILLER_FAILED", response.message());
            case ACCEPTED -> BillerPaymentResult.accepted(
                    response.billerReference(), "BILLER_ACCEPTED", response.message());
            case UNKNOWN -> BillerPaymentResult.timeout(
                    response.billerReference(), "BILLER_UNKNOWN", response.message());
        };
    }
}
