package com.example.paylink.BillerIntegration.service;

import com.example.paylink.BillerCatalog.dto.BillerResponse;
import com.example.paylink.BillerCatalog.dto.BillerServiceResponse;
import com.example.paylink.BillerCatalog.service.BillerCatalogService;
import com.example.paylink.BillerIntegration.adapter.BillerAdapter;
import com.example.paylink.BillerIntegration.config.BillerIntegrationProperties;
import com.example.paylink.BillerIntegration.dto.*;
import com.example.paylink.BillerIntegration.exception.BillerIntegrationException;
import com.example.paylink.BillerIntegration.exception.BillerTimeoutException;
import com.example.paylink.BillerIntegration.exception.BillerValidationException;
import com.example.paylink.BillerIntegration.model.PendingBillerRetry;
import com.example.paylink.BillerIntegration.port.BillerIntegrationPort;
import com.example.paylink.BillerIntegration.repository.PendingBillerRetryRepository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class BillerIntegrationService implements BillerIntegrationPort {
    private final BillerCatalogService catalog;
    private final List<BillerAdapter> adapters;
    private final BillerIntegrationProperties properties;
    private final PendingBillerRetryRepository retryRepository;
    private final ObjectMapper mapper;

    public BillerIntegrationService(BillerCatalogService catalog, List<BillerAdapter> adapters,
            BillerIntegrationProperties properties, PendingBillerRetryRepository retryRepository,
            ObjectMapper mapper) {
        this.catalog = catalog; this.adapters = adapters; this.properties = properties;
        this.retryRepository = retryRepository; this.mapper = mapper;
    }

    @Override
    public BillInquiryResponse inquire(BillInquiryRequest request) {
        if (request == null || request.billerId() == null || request.serviceId() == null) {
            throw new BillerValidationException("Biller ID and service ID are required");
        }
        BillerResponse biller = requireActiveBiller(request.billerId());
        BillerServiceResponse service = requireActiveService(request.billerId(), request.serviceId());
        if (!service.inquirySupported()) throw new BillerValidationException("This biller service does not support live inquiry");
        validateRequiredFields(service.requiredInputFields(), request.inputFields());
        AdapterInquiryResult result = adapterFor(biller.name()).inquire(request.inputFields());
        return new BillInquiryResponse(biller.billerId(), service.serviceId(), result.billerReference(),
                result.amount(), "EGP", result.message());
    }

    @Override
    public BillerPaymentResponse submitPayment(BillerPaymentRequest request) {
        if (request == null || request.billerId() == null || request.serviceId() == null
                || request.paymentReference() == null || request.paymentReference().isBlank()
                || request.amount() == null || request.amount().signum() <= 0) {
            throw new BillerValidationException("Biller, service, payment reference and positive amount are required");
        }
        BillerResponse biller = requireActiveBiller(request.billerId());
        BillerServiceResponse service = requireActiveService(request.billerId(), request.serviceId());
        validateRequiredFields(service.requiredInputFields(), request.inputFields());
        if (request.amount().compareTo(service.minPayment()) < 0 || request.amount().compareTo(service.maxPayment()) > 0) {
            throw new BillerValidationException("Payment amount is outside the configured service limits");
        }
        String callbackUrl = properties.getCallbackBaseUrl().replaceAll("/$", "")
                + "/api/biller-integration/callbacks/topupnet";
        BillerAdapter adapter = adapterFor(biller.name());
        try {
            AdapterPaymentResult result = adapter.pay(request, callbackUrl);
            return new BillerPaymentResponse(request.paymentReference(), result.billerReference(), result.outcome(),
                    result.message(), result.outcome() == BillerOutcome.SUCCESS || result.outcome() == BillerOutcome.FAILED);
        } catch (BillerTimeoutException ex) {
            scheduleRetry(request, biller.name());
            return new BillerPaymentResponse(request.paymentReference(), null, BillerOutcome.UNKNOWN,
                    "Biller did not respond within the configured timeout; payment result is unknown", false);
        } catch (BillerIntegrationException ex) {
            // A connection failure after dispatch cannot safely be treated as a definitive failure.
            scheduleRetry(request, biller.name());
            return new BillerPaymentResponse(request.paymentReference(), null, BillerOutcome.UNKNOWN,
                    "Biller communication failed; payment result is unknown", false);
        }
    }

    @Override
    public BillerPaymentResponse queryPayment(String billerId, String paymentReference) {
        if (billerId == null || billerId.isBlank() || paymentReference == null || paymentReference.isBlank()) {
            throw new BillerValidationException("Biller ID and payment reference are required");
        }
        BillerResponse biller = catalog.getBillerById(billerId);
        BillerAdapter adapter = adapterFor(biller.name());
        try {
            AdapterPaymentResult result = adapter.queryPayment(paymentReference);
            return new BillerPaymentResponse(paymentReference, result.billerReference(), result.outcome(),
                    result.message(), result.outcome() == BillerOutcome.SUCCESS || result.outcome() == BillerOutcome.FAILED);
        } catch (BillerTimeoutException ex) {
            return new BillerPaymentResponse(paymentReference, null, BillerOutcome.UNKNOWN,
                    "Biller status inquiry timed out", false);
        } catch (BillerIntegrationException ex) {
            return new BillerPaymentResponse(paymentReference, null, BillerOutcome.UNKNOWN,
                    "Biller status inquiry failed: " + ex.getMessage(), false);
        }
    }

    public BillerAdapter adapterFor(String billerName) {
        return adapters.stream().filter(adapter -> adapter.supports(billerName)).findFirst()
                .orElseThrow(() -> new BillerIntegrationException("No adapter is registered for biller " + billerName));
    }

    private BillerResponse requireActiveBiller(String billerId) {
        return catalog.getActiveBillers().stream().filter(b -> b.billerId().equals(billerId)).findFirst()
                .orElseThrow(() -> new BillerValidationException("Biller does not exist or is disabled"));
    }
    private BillerServiceResponse requireActiveService(String billerId, String serviceId) {
        return catalog.getServicesByBillerId(billerId).stream().filter(s -> s.serviceId().equals(serviceId)).findFirst()
                .orElseThrow(() -> new BillerValidationException("Service does not exist or is disabled"));
    }
    private void validateRequiredFields(String required, Map<String, String> supplied) {
        if (required == null || required.isBlank()) return;
        String normalized = required.trim();
        if (normalized.startsWith("[") && normalized.endsWith("]")) {
            normalized = normalized.substring(1, normalized.length() - 1).replace("\"", "");
        }
        for (String field : normalized.split("[,;]")) {
            String name = field.trim();
            if (!name.isEmpty() && (supplied == null || supplied.get(name) == null || supplied.get(name).isBlank())) {
                throw new BillerValidationException("Missing required biller input field: " + name);
            }
        }
    }
    private void scheduleRetry(BillerPaymentRequest request, String billerName) {
        if (properties.getRetryDelays().isEmpty()) return;
        try {
            String json = mapper.writeValueAsString(request.inputFields() == null ? Map.of() : request.inputFields());
            Instant firstRetry = Instant.now().plus(properties.getRetryDelays().get(0));
            retryRepository.findById(request.paymentReference()).ifPresentOrElse(existing -> { },
                    () -> retryRepository.save(new PendingBillerRetry(request.paymentReference(), request.billerId(),
                            request.serviceId(), billerName, request.amount(), json, firstRetry)));
        } catch (JacksonException ex) {
            throw new BillerIntegrationException("Could not persist biller retry request", ex);
        }
    }
}
