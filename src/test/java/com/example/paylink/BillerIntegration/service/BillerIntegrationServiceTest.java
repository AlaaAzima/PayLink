package com.example.paylink.BillerIntegration.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;
import com.example.paylink.BillerCatalog.dto.BillerResponse;
import com.example.paylink.BillerCatalog.dto.BillerServiceResponse;
import com.example.paylink.BillerCatalog.service.BillerCatalogService;
import com.example.paylink.BillerIntegration.adapter.BillerAdapter;
import com.example.paylink.BillerIntegration.config.BillerIntegrationProperties;
import com.example.paylink.BillerIntegration.dto.AdapterInquiryResult;
import com.example.paylink.BillerIntegration.dto.BillInquiryRequest;
import com.example.paylink.BillerIntegration.exception.BillerIntegrationException;
import com.example.paylink.BillerIntegration.repository.PendingBillerRetryRepository;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BillerIntegrationServiceTest {
    private BillerCatalogService catalog;
    private BillerAdapter electro;
    private BillerIntegrationService service;
    @BeforeEach void setUp() {
        catalog = mock(BillerCatalogService.class); electro = mock(BillerAdapter.class);
        when(electro.protocol()).thenReturn("REST/JSON");
        when(electro.supports("ElectroCo")).thenReturn(true);
        service = new BillerIntegrationService(catalog, List.of(electro), new BillerIntegrationProperties(),
                mock(PendingBillerRetryRepository.class), JsonMapper.builder().build());
        when(catalog.getActiveBillers()).thenReturn(List.of(new BillerResponse("ELECTROCO", "ElectroCo", "REST/JSON", true)));
        when(catalog.getServicesByBillerId("ELECTROCO")).thenReturn(List.of(new BillerServiceResponse(
                "ELECTRICITY_BILL", "ELECTROCO", "ElectroCo", "Electricity bills", "meterNumber",
                new BigDecimal("5.00"), new BigDecimal("10000.00"), true, true)));
    }
    @Test void inquiryUsesCatalogAndAdapter() {
        when(electro.inquire(Map.of("meterNumber", "123")))
                .thenReturn(new AdapterInquiryResult("ECO-123", new BigDecimal("350.00"), "Bill found"));
        var response = service.inquire(new BillInquiryRequest("ELECTROCO", "ELECTRICITY_BILL", Map.of("meterNumber", "123")));
        assertEquals(new BigDecimal("350.00"), response.principalAmount());
        verify(electro).inquire(Map.of("meterNumber", "123"));
    }
    @Test void inquiryRejectsMissingRequiredFields() {
        assertThrows(BillerIntegrationException.class,
                () -> service.inquire(new BillInquiryRequest("ELECTROCO", "ELECTRICITY_BILL", Map.of())));
        verifyNoInteractions(electro);
    }
}
