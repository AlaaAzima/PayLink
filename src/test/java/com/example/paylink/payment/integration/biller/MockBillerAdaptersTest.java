package com.example.paylink.payment.integration.biller;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MockBillerAdaptersTest {

    private final BillerPaymentRequest request = new BillerPaymentRequest(
            "PAY-1",
            "electroco",
            "electricity",
            new BigDecimal("100.00"),
            "EGP",
            Map.of("meterNumber", "123"));

    @Test
    void electroCoMockUsesRestContractBoundaryAndNormalizesSuccess() {
        MockElectroCoBillerAdapter adapter = new MockElectroCoBillerAdapter();

        assertThat(adapter.protocol()).isEqualTo("REST_JSON");
        assertThat(adapter.pay(request).status()).isEqualTo(BillerPaymentStatus.COMPLETED);
    }

    @Test
    void aquaCoMockUsesSoapContractBoundaryAndNormalizesSuccess() {
        MockAquaCoBillerAdapter adapter = new MockAquaCoBillerAdapter();

        assertThat(adapter.protocol()).isEqualTo("SOAP_XML");
        assertThat(adapter.pay(request).status()).isEqualTo(BillerPaymentStatus.COMPLETED);
    }

    @Test
    void topUpNetMockUsesAsyncContractBoundaryAndReturnsAccepted() {
        MockTopUpNetBillerAdapter adapter = new MockTopUpNetBillerAdapter();

        assertThat(adapter.protocol()).isEqualTo("ASYNC_REST_JSON");
        assertThat(adapter.pay(request).status()).isEqualTo(BillerPaymentStatus.ACCEPTED);
    }

    @Test
    void routerSelectsAdapterByBillerIdWithoutChangingPaymentContract() {
        MockBillerPaymentRouter router = new MockBillerPaymentRouter(
                new MockElectroCoBillerAdapter(),
                new MockAquaCoBillerAdapter(),
                new MockTopUpNetBillerAdapter());

        assertThat(router.pay(request).responseCode()).isEqualTo("ELECTROCO_OK");
        assertThat(router.pay(requestFor("aquaco")).responseCode())
                .isEqualTo("AQUACO_OK");
        assertThat(router.pay(requestFor("topupnet")).status())
                .isEqualTo(BillerPaymentStatus.ACCEPTED);
    }

    private BillerPaymentRequest requestFor(String billerId) {
        return new BillerPaymentRequest(
                "PAY-1", billerId, "service", new BigDecimal("100.00"), "EGP", Map.of());
    }
}
