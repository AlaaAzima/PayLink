package com.example.paylink.BillerCatalog.service;
import com.example.paylink.BillerCatalog.model.Biller;
import com.example.paylink.BillerCatalog.model.BillerService;
import org.springframework.stereotype.Service;
import com.example.paylink.BillerCatalog.repository.BillerRepository;
import com.example.paylink.BillerCatalog.repository.BillerServiceRepository;
import com.example.paylink.BillerCatalog.dto.*;

import java.util.List;

@Service
public class BillerCatalogService {
    private final BillerRepository billerRepository;
    private final BillerServiceRepository billerServiceRepository;

    private BillerResponse mapToBillerResponse(Biller biller) {
        return new BillerResponse(
                biller.getBillerId(),
                biller.getName(),
                biller.getIntegrationProtocol(),
                biller.getEnabled()
        );
    }
    private BillerServiceResponse mapToServiceResponse(BillerService service) {
        return new BillerServiceResponse(
                service.getServiceId(),
                service.getBiller().getBillerId(),
                service.getBiller().getName(),
                service.getName(),
                service.getRequiredInputFields(),
                service.getMinPayment(),
                service.getMaxPayment(),
                service.isInquirySupported(),
                service.getEnabled()
        );
    }

    public BillerCatalogService(BillerRepository billerRepository, BillerServiceRepository billerServiceRepository) {
        this.billerRepository = billerRepository;
        this.billerServiceRepository = billerServiceRepository;
    }

    public List<BillerResponse> getActiveBillers() {
        return billerRepository.findByEnabledTrue()
                .stream()
                .map(this::mapToBillerResponse)
                .toList();
    }

    public List<BillerServiceResponse> getServicesByBillerId(String billerId) {
        return billerServiceRepository.findByBiller_BillerId(billerId)
                .stream()
                .filter(BillerService::isEnabled)
                .map(this::mapToServiceResponse)
                .toList();
    }


}
