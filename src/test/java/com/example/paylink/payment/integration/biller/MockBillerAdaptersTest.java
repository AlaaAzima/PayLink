package com.example.paylink.payment.integration.biller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.paylink.BillerIntegration.dto.BillInquiryResponse;
import com.example.paylink.BillerIntegration.dto.BillerOutcome;
import com.example.paylink.BillerIntegration.dto.BillerPaymentResponse;
import com.example.paylink.BillerIntegration.exception.BillerIntegrationException;
import com.example.paylink.BillerIntegration.exception.BillerValidationException;
import com.example.paylink.BillerIntegration.port.BillerIntegrationPort;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MockBillerAdaptersTest {

    private final BillerPaymentRequest request = new BillerPaymentRequest(
            "PAY-1",
            "ELECTROCO",
            "ELECTRICITY_BILL",
            new BigDecimal("100.00"),
            "EGP",
            Map.of("meterNumber", "123"));

    @Test
    void adapterTranslatesSuccessAcceptedFailedAndUnknownOutcomes() {
        BillerIntegrationPort integrationPort = mock(BillerIntegrationPort.class);
        BillerIntegrationPaymentAdapter adapter = new BillerIntegrationPaymentAdapter(integrationPort);

        when(integrationPort.submitPayment(any()))
                .thenReturn(new BillerPaymentResponse("PAY-1", "ECO-1", BillerOutcome.SUCCESS, "Paid", true))
                .thenReturn(new BillerPaymentResponse("PAY-1", "TOPUP-1", BillerOutcome.ACCEPTED, "Accepted", false))
                .thenReturn(new BillerPaymentResponse("PAY-1", "AQUA-1", BillerOutcome.FAILED, "Rejected", true))
                .thenReturn(new BillerPaymentResponse("PAY-1", null, BillerOutcome.UNKNOWN, "Timed out", false));

        assertThat(adapter.pay(request).status()).isEqualTo(BillerPaymentStatus.COMPLETED);
        assertThat(adapter.pay(request).status()).isEqualTo(BillerPaymentStatus.ACCEPTED);
        assertThat(adapter.pay(request).status()).isEqualTo(BillerPaymentStatus.FAILED);
        assertThat(adapter.pay(request).status()).isEqualTo(BillerPaymentStatus.TIMEOUT);
    }

    @Test
    void adapterTreatsIntegrationExceptionsAsTimeoutAndUnsupportedInquiryAsUnsupported() {
        BillerIntegrationPort integrationPort = mock(BillerIntegrationPort.class);
        BillerIntegrationPaymentAdapter adapter = new BillerIntegrationPaymentAdapter(integrationPort);

        when(integrationPort.submitPayment(any())).thenThrow(new BillerIntegrationException("Connection error"));
        assertThat(adapter.pay(request).status()).isEqualTo(BillerPaymentStatus.TIMEOUT);

        when(integrationPort.inquire(new com.example.paylink.BillerIntegration.dto.BillInquiryRequest(
                "TOPUPNET", "MOBILE_TOPUP", Map.of())))
                .thenThrow(new BillerValidationException("This biller service does not support live inquiry"));
        assertThat(adapter.inquire("TOPUPNET", "MOBILE_TOPUP", Map.of()).supported()).isFalse();

        when(integrationPort.inquire(new com.example.paylink.BillerIntegration.dto.BillInquiryRequest(
                "ELECTROCO", "ELECTRICITY_BILL", Map.of("meterNumber", "123"))))
                .thenReturn(new BillInquiryResponse(
                        "ELECTROCO", "ELECTRICITY_BILL", "ECO-REF", new BigDecimal("350.00"), "EGP", "OK"));
        BillerInquiryResult inquiry = adapter.inquire("ELECTROCO", "ELECTRICITY_BILL", Map.of("meterNumber", "123"));
        assertThat(inquiry.supported()).isTrue();
        assertThat(inquiry.principalAmount()).isEqualByComparingTo("350.00");
    }
}
