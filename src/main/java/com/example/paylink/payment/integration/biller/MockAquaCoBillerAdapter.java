package com.example.paylink.payment.integration.biller;

import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/** Mock AquaCo adapter behind the existing SOAP/XML protocol boundary. */
@Component
@Qualifier("aquaCoBillerAdapter")
public class MockAquaCoBillerAdapter extends AbstractMockBillerAdapter {

    public MockAquaCoBillerAdapter() {
        super("AQUACO", "AQUACO_OK");
    }

    public String protocol() {
        return "SOAP_XML";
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
