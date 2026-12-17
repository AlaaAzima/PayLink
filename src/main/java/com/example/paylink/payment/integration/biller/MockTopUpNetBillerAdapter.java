package com.example.paylink.payment.integration.biller;

import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/** Mock TopUpNet adapter behind the existing asynchronous REST/JSON boundary. */
@Component
@Qualifier("topUpNetBillerAdapter")
public class MockTopUpNetBillerAdapter extends AbstractMockBillerAdapter {

    public MockTopUpNetBillerAdapter() {
        super("TOPUPNET", "TOPUPNET_ACCEPTED");
    }

    public String protocol() {
        return "ASYNC_REST_JSON";
    }

    @Override
    public BillerPaymentResult pay(BillerPaymentRequest request) {
        return asynchronousResult(request);
    }

    @Override
    public BillerPaymentResult queryStatus(BillerPaymentRequest request) {
        return asynchronousResult(request);
    }

    @Override
    public BillerInquiryResult inquire(String billerId, String billerServiceId,
                                       Map<String, String> customerInputs) {
        return inquiry(billerServiceId, customerInputs);
    }
}
