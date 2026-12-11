
package com.example.paylink.BillerCatalog.service;

import com.example.paylink.BillerCatalog.model.Biller;
import com.example.paylink.BillerCatalog.model.BillerService;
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

        Biller biller = new Biller(
                request.name(),
                request.integrationProtocol(),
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
        biller.setIntegrationProtocol(request.integrationProtocol());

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
