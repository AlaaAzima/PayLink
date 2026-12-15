
package com.example.paylink.BillerCatalog.service;

import com.example.paylink.BillerCatalog.model.Biller;
import com.example.paylink.BillerCatalog.model.BillerService;
import com.example.paylink.BillerCatalog.model.IntegrationProtocol;
import com.example.paylink.BillerCatalog.repository.BillerRepository;
import com.example.paylink.BillerCatalog.repository.BillerServiceRepository;
import com.example.paylink.BillerCatalog.dto.BillerRequest;
import com.example.paylink.BillerCatalog.dto.BillerResponse;
import com.example.paylink.BillerCatalog.dto.BillerServiceRequest;
import com.example.paylink.BillerCatalog.dto.BillerServiceResponse;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

@Service
@Transactional
public class BillerCatalogService {

    private final BillerRepository billerRepository;
    private final BillerServiceRepository billerServiceRepository;

    private static final BigDecimal MIN_PAYMENT =
            new BigDecimal("5.00");

    private static final BigDecimal MAX_PAYMENT =
            new BigDecimal("10000.00");


    // Constructor Injection
    public BillerCatalogService(
            BillerRepository billerRepository,
            BillerServiceRepository billerServiceRepository) {

        this.billerRepository = billerRepository;
        this.billerServiceRepository = billerServiceRepository;
    }


    // Convert Biller Entity to BillerResponse DTO
    private BillerResponse mapToBillerResponse(Biller biller) {

        return new BillerResponse(
                biller.getBillerId(),
                biller.getName(),
                biller.getIntegrationProtocol(),
                biller.isEnabled()
        );
    }


    // Convert BillerService Entity to BillerServiceResponse DTO
    private BillerServiceResponse mapToServiceResponse(
            BillerService service) {

        return new BillerServiceResponse(
                service.getServiceId(),
                service.getBiller().getBillerId(),
                service.getBiller().getName(),
                service.getName(),
                service.getRequiredInputFields(),
                service.getMinPayment(),
                service.getMaxPayment(),
                service.isInquirySupported(),
                service.isEnabled()
        );
    }


    // 1. Get all active Billers
    @Transactional(readOnly = true)
    public List<BillerResponse> getActiveBillers() {

        return billerRepository.findByEnabledTrue()
                .stream()
                .map(this::mapToBillerResponse)
                .toList();
    }


    // 2. Get active Services for a specific Biller
    @Transactional(readOnly = true)
    public List<BillerServiceResponse> getServicesByBillerId(
            String billerId) {

        Biller biller = billerRepository.findById(billerId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Biller not found"
                ));

        if (!biller.isEnabled()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Biller is disabled"
            );
        }

        return billerServiceRepository
                .findByBiller_BillerId(billerId)
                .stream()
                .filter(BillerService::isEnabled)
                .map(this::mapToServiceResponse)
                .toList();
    }


    // 3. Add a new Biller
    public BillerResponse addBiller(BillerRequest request) {

        boolean enabled = request.enabled() == null
                || request.enabled();

        IntegrationProtocol protocol = IntegrationProtocol.from(request.integrationProtocol());
        Biller biller = new Biller(
                request.name(),
                protocol.name(),
                enabled
        );

        Biller savedBiller = billerRepository.save(biller);

        return mapToBillerResponse(savedBiller);
    }


    // 4. Update an existing Biller
    public BillerResponse updateBiller(
            String billerId,
            BillerRequest request) {

        Biller biller = billerRepository.findById(billerId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Biller not found"
                ));

        biller.setName(request.name());
        biller.setIntegrationProtocol(IntegrationProtocol.from(request.integrationProtocol()).name());

        if (request.enabled() != null) {
            biller.setEnabled(request.enabled());
        }

        Biller updatedBiller = billerRepository.save(biller);

        return mapToBillerResponse(updatedBiller);
    }


    // 5. Disable a Biller
    public BillerResponse disableBiller(String billerId) {

        Biller biller = billerRepository.findById(billerId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Biller not found"
                ));

        biller.setEnabled(false);

        Biller updatedBiller = billerRepository.save(biller);

        return mapToBillerResponse(updatedBiller);
    }


    // 6. Add a new Service
    public BillerServiceResponse addService(
            BillerServiceRequest request) {

        Biller biller = billerRepository
                .findById(request.billerId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Biller not found"
                ));

        if (!biller.isEnabled()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Cannot add a service to a disabled Biller"
            );
        }

        BigDecimal minPayment = request.minPayment() != null
                ? request.minPayment()
                : MIN_PAYMENT;

        BigDecimal maxPayment = request.maxPayment() != null
                ? request.maxPayment()
                : MAX_PAYMENT;

        validatePaymentLimits(minPayment, maxPayment);

        boolean enabled = request.enabled() == null
                || request.enabled();

        BillerService service = new BillerService(
                request.name(),
                biller,
                minPayment,
                maxPayment,
                request.requiredInputFields(),
                request.inquirySupported(),
                enabled
        );

        BillerService savedService =
                billerServiceRepository.save(service);

        return mapToServiceResponse(savedService);
    }


    // 7. Update an existing Service
    public BillerServiceResponse updateService(
            String serviceId,
            BillerServiceRequest request) {

        BillerService service = billerServiceRepository
                .findById(serviceId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Service not found"
                ));

        if (!service.getBiller().getBillerId()
                .equals(request.billerId())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A service cannot be moved to another Biller"
            );
        }

        BigDecimal minPayment = request.minPayment() != null
                ? request.minPayment()
                : service.getMinPayment();

        BigDecimal maxPayment = request.maxPayment() != null
                ? request.maxPayment()
                : service.getMaxPayment();

        validatePaymentLimits(minPayment, maxPayment);

        service.setName(request.name());
        service.setRequiredInputFields(
                request.requiredInputFields()
        );
        service.setMinPayment(minPayment);
        service.setMaxPayment(maxPayment);
        service.setInquirySupported(
                request.inquirySupported()
        );

        if (request.enabled() != null) {
            service.setEnabled(request.enabled());
        }

        BillerService updatedService =
                billerServiceRepository.save(service);

        return mapToServiceResponse(updatedService);
    }


    // 8. Disable a Service
    public BillerServiceResponse disableService(String serviceId) {

        BillerService service = billerServiceRepository
                .findById(serviceId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Service not found"
                ));

        service.setEnabled(false);

        BillerService updatedService =
                billerServiceRepository.save(service);

        return mapToServiceResponse(updatedService);
    }


    /** Returns one active biller after verifying that it can accept payments. */
    @Transactional(readOnly = true)
    public BillerResponse getActiveBillerById(String billerId) {
        Biller biller = billerRepository.findById(billerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Biller not found"));
        if (!biller.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Biller is disabled");
        }
        return mapToBillerResponse(biller);
    }

    /** Returns one active service belonging to the supplied active biller. */
    @Transactional(readOnly = true)
    public BillerServiceResponse getActiveServiceById(String billerId, String serviceId) {
        getActiveBillerById(billerId);
        BillerService service = billerServiceRepository
                .findByServiceIdAndBiller_BillerId(serviceId, billerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Service not found for the supplied biller"));
        if (!service.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Biller service is disabled");
        }
        return mapToServiceResponse(service);
    }

    /** Validates an amount against the configured limits of an active service. */
    @Transactional(readOnly = true)
    public BillerServiceResponse validatePaymentAmount(String billerId, String serviceId, BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment amount must be positive");
        }
        BillerServiceResponse service = getActiveServiceById(billerId, serviceId);
        if (amount.compareTo(service.minPayment()) < 0 || amount.compareTo(service.maxPayment()) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Payment amount must be between " + service.minPayment() + " and " + service.maxPayment());
        }
        return service;
    }

    @Transactional(readOnly = true)
    public boolean isInquirySupported(String billerId, String serviceId) {
        return getActiveServiceById(billerId, serviceId).inquirySupported();
    }

    /** Required fields are stored as comma-separated names or a JSON string array. */
    @Transactional(readOnly = true)
    public List<String> getRequiredInputFields(String billerId, String serviceId) {
        String raw = getActiveServiceById(billerId, serviceId).requiredInputFields();
        if (raw == null || raw.isBlank()) return List.of();
        String value = raw.trim();
        if (value.startsWith("[") && value.endsWith("]")) {
            value = value.substring(1, value.length() - 1);
        }
        return java.util.Arrays.stream(value.split(","))
                .map(String::trim)
                .map(item -> item.replaceAll("^\"|\"$", ""))
                .filter(item -> !item.isBlank())
                .distinct()
                .toList();
    }

    @Transactional(readOnly = true)
    public void validateCustomerInputs(String billerId, String serviceId, java.util.Map<String, String> inputs) {
        java.util.Map<String, String> safeInputs = inputs == null ? java.util.Map.of() : inputs;
        List<String> missing = getRequiredInputFields(billerId, serviceId).stream()
                .filter(field -> safeInputs.get(field) == null || safeInputs.get(field).isBlank())
                .toList();
        if (!missing.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Missing required customer input fields: " + String.join(", ", missing));
        }
    }

    // 9. Validate Service Payment Limits
    private void validatePaymentLimits(
            BigDecimal minPayment,
            BigDecimal maxPayment) {

        if (minPayment.compareTo(MIN_PAYMENT) < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Minimum payment cannot be less than 5 EGP"
            );
        }

        if (maxPayment.compareTo(MAX_PAYMENT) > 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Maximum payment cannot exceed 10000 EGP"
            );
        }

        if (minPayment.compareTo(maxPayment) > 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Minimum payment cannot be greater than maximum payment"
            );
        }
    }
}
