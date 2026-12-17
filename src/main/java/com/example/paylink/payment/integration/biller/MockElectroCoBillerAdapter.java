package com.example.paylink.payment.integration.biller;

import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/** Mock ElectroCo adapter behind the existing REST/JSON protocol boundary. */
@Component
@Qualifier("electroCoBillerAdapter")
public class MockElectroCoBillerAdapter extends AbstractMockBillerAdapter {

    public MockElectroCoBillerAdapter() {
        super("ELECTROCO", "ELECTROCO_OK");
    }

    public String protocol() {
        return "REST_JSON";
    }

    @Override
    public BillerPaymentResult pay(BillerPaymentRequest request) {
        return synchronousResult(request);
    }

    @Override
    public BillerPaymentResult queryStatus(BillerPaymentRequest request) {
        return synchronousResult(request);
    }

    @Override
    public BillerInquiryResult inquire(String billerId, String billerServiceId,
                                       Map<String, String> customerInputs) {
        return inquiry(billerServiceId, customerInputs);
    }
}
