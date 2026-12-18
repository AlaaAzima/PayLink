package com.example.paylink.BillerIntegration.config;

import com.example.paylink.BillerCatalog.model.Biller;
import com.example.paylink.BillerCatalog.model.BillerService;
import com.example.paylink.BillerCatalog.repository.BillerRepository;
import com.example.paylink.BillerCatalog.repository.BillerServiceRepository;
import java.math.BigDecimal;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Seeds the default PayLink billers (ElectroCo, AquaCo, TopUpNet) idempotently. */
@Configuration
@ConditionalOnProperty(
        prefix = "paylink.biller-integration",
        name = "seed-catalog",
        havingValue = "true",
        matchIfMissing = true)
public class MockBillerCatalogInitializer {
    @Bean
    CommandLineRunner seedMockBillerCatalog(BillerRepository billers, BillerServiceRepository services) {
        return args -> {
            seed(billers, services, "ELECTROCO", "ElectroCo", "REST/JSON", "ELECTRICITY_BILL",
                    "Electricity bills", "meterNumber", true);
            seed(billers, services, "AQUACO", "AquaCo", "SOAP/XML", "WATER_BILL",
                    "Water bills", "accountNumber", true);
            seed(billers, services, "TOPUPNET", "TopUpNet", "REST/JSON/ASYNC", "MOBILE_TOPUP",
                    "Mobile top-up", "phoneNumber", false);
        };
    }
    private void seed(BillerRepository billers, BillerServiceRepository services, String billerId,
            String name, String protocol, String serviceId, String serviceName, String requiredField,
            boolean inquirySupported) {
        Biller biller = billers.findById(billerId).orElseGet(() -> {
            Biller value = new Biller(name, protocol, true);
            value.setBillerId(billerId);
            return billers.save(value);
        });
        if (!services.existsById(serviceId)) {
            BillerService service = new BillerService(serviceName, biller, BigDecimal.valueOf(5),
                    BigDecimal.valueOf(10000), requiredField, inquirySupported, true);
            service.setServiceId(serviceId);
            services.save(service);
        }
    }
}
