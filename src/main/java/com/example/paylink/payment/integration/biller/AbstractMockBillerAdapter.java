package com.example.paylink.payment.integration.biller;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Map;

/**
 * Shared deterministic behavior for the three local biller doubles.
 *
 * <p>This class intentionally implements only the existing protocol-agnostic port. The project
 * does not contain external biller payload contracts, URLs, credentials, or schemas, so no
 * invented wire format is introduced here.</p>
 */
abstract class AbstractMockBillerAdapter implements BillerPaymentPort {

    private final String billerName;
    private final String successCode;

    protected AbstractMockBillerAdapter(String billerName, String successCode) {
        this.billerName = billerName;
        this.successCode = successCode;
    }

    protected final BillerPaymentResult synchronousResult(BillerPaymentRequest request) {
        String signal = signal(request);
        if (signal.contains("timeout")) {
            return BillerPaymentResult.timeout(null, billerName + "_TIMEOUT",
                    billerName + " mock did not answer within the configured timeout");
        }
        if (signal.contains("fail")) {
            return BillerPaymentResult.failed(null, billerName + "_FAILED",
                    billerName + " mock refused the payment");
        }
        return BillerPaymentResult.completed(
                billerName + "-" + request.paymentReference(), successCode,
                billerName + " mock confirmed the payment");
    }

    protected final BillerPaymentResult asynchronousResult(BillerPaymentRequest request) {
        String signal = signal(request);
        if (signal.contains("timeout")) {
            return BillerPaymentResult.timeout(null, "TOPUPNET_TIMEOUT",
                    "TopUpNet mock did not answer within the configured timeout");
        }
        if (signal.contains("fail")) {
            return BillerPaymentResult.failed(null, "TOPUPNET_FAILED",
                    "TopUpNet mock rejected the payment");
        }
        return BillerPaymentResult.accepted(
                "TOPUPNET-" + request.paymentReference(), "TOPUPNET_ACCEPTED",
                "TopUpNet mock accepted the payment; awaiting callback");
    }

    protected final BillerInquiryResult inquiry(String serviceId,
                                                 Map<String, String> customerInputs) {
        BigDecimal amount = new BigDecimal("100.00");
        String raw = customerInputs == null ? null : customerInputs.get("amount");
        if (raw != null && !raw.isBlank()) {
            try {
                amount = new BigDecimal(raw.trim());
            } catch (NumberFormatException ignored) {
                // Keep the deterministic mock amount.
            }
        }
        return new BillerInquiryResult(
                amount, "EGP", billerName + "-INQ-" + serviceId,
                billerName + " mock bill inquiry", true);
    }

    private String signal(BillerPaymentRequest request) {
        return String.join(" ", request.customerInputs().values()).toLowerCase(Locale.ROOT);
    }
}
