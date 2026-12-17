package com.example.paylink.payment.integration.biller;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Deterministic mock biller used until the Biller Integration module provides real adapters
 * (one per biller) behind {@link BillerPaymentPort}. It lets Payment Processing run end-to-end
 * and lets tests/demos tell the mock to misbehave through the customer inputs, exactly like the
 * mock servers described in the Student Brief:
 *
 * <ul>
 *   <li>any input value containing {@code timeout} → TIMEOUT (no answer within 10s)</li>
 *   <li>any input value containing {@code fail} → FAILED (explicit refusal)</li>
 *   <li>any input value containing {@code accepted} or {@code async} → ACCEPTED (callback later)</li>
 *   <li>otherwise → COMPLETED</li>
 * </ul>
 *
 * <p>Replace this bean with the real Biller Integration adapters when that module is delivered;
 * no Payment code changes are required.
 */
@Component
public class MockBillerPaymentAdapter implements BillerPaymentPort {

    @Override
    public BillerPaymentResult pay(BillerPaymentRequest request) {
        return judge(request);
    }

    @Override
    public BillerPaymentResult queryStatus(BillerPaymentRequest request) {
        // A status inquiry follows the same deterministic mock rules as the original call.
        return judge(request);
    }

    @Override
    public BillerInquiryResult inquire(String billerId, String billerServiceId,
                                         Map<String, String> customerInputs) {
        BigDecimal amount = new BigDecimal("100.00");
        String raw = customerInputs == null ? null : customerInputs.get("amount");
        if (raw != null && !raw.isBlank()) {
            try {
                amount = new BigDecimal(raw.trim());
            } catch (NumberFormatException ignored) {
                // keep the default mock bill amount
            }
        }
        return new BillerInquiryResult(
                amount, "EGP", "MOCK-INQ-" + billerServiceId, "Mock bill inquiry amount", true);
    }

    private BillerPaymentResult judge(BillerPaymentRequest request) {
        String signal = String.join(" ",
                request.customerInputs().values()).toLowerCase(Locale.ROOT);
        if (signal.contains("timeout")) {
            return BillerPaymentResult.timeout(
                    null, "MOCK_TIMEOUT", "Mock biller did not answer within the timeout");
        }
        if (signal.contains("fail")) {
            return BillerPaymentResult.failed(
                    null, "MOCK_DECLINED", "Mock biller declined the payment");
        }
        if (signal.contains("accepted") || signal.contains("async")) {
            return BillerPaymentResult.accepted(
                    null, "MOCK_ACCEPTED", "Mock biller accepted the payment; awaiting callback");
        }
        return BillerPaymentResult.completed(
                "MOCK-" + request.paymentReference(), "MOCK_OK", "Mock biller confirmed the payment");
    }
}
