package com.example.paylink.payment.integration.biller;

import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * Selects one of the three mock billers while exposing exactly the existing Payment port.
 */
@Component
@Primary
public class MockBillerPaymentRouter implements BillerPaymentPort {

    private final BillerPaymentPort electroCo;
    private final BillerPaymentPort aquaCo;
    private final BillerPaymentPort topUpNet;
    private final BillerPaymentPort fallback;

    @Autowired
    public MockBillerPaymentRouter(
            @Qualifier("electroCoBillerAdapter") BillerPaymentPort electroCo,
            @Qualifier("aquaCoBillerAdapter") BillerPaymentPort aquaCo,
            @Qualifier("topUpNetBillerAdapter") BillerPaymentPort topUpNet) {
        this(electroCo, aquaCo, topUpNet, new MockBillerPaymentAdapter());
    }

    MockBillerPaymentRouter(BillerPaymentPort electroCo, BillerPaymentPort aquaCo,
                            BillerPaymentPort topUpNet, BillerPaymentPort fallback) {
        this.electroCo = electroCo;
        this.aquaCo = aquaCo;
        this.topUpNet = topUpNet;
        this.fallback = fallback;
    }

    public MockBillerPaymentRouter(MockElectroCoBillerAdapter electroCo,
                                   MockAquaCoBillerAdapter aquaCo,
                                   MockTopUpNetBillerAdapter topUpNet) {
        this(electroCo, aquaCo, topUpNet, new MockBillerPaymentAdapter());
    }

    @Override
    public BillerPaymentResult pay(BillerPaymentRequest request) {
        return adapterFor(request.billerId()).pay(request);
    }

    @Override
    public BillerPaymentResult queryStatus(BillerPaymentRequest request) {
        return adapterFor(request.billerId()).queryStatus(request);
    }

    @Override
    public BillerInquiryResult inquire(String billerId, String billerServiceId,
                                       Map<String, String> customerInputs) {
        return adapterFor(billerId).inquire(billerId, billerServiceId, customerInputs);
    }

    private BillerPaymentPort adapterFor(String billerId) {
        String normalized = billerId == null ? "" : billerId.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "electroco", "electro-co", "electricity" -> electroCo;
            case "aquaco", "aqua-co", "water" -> aquaCo;
            case "topupnet", "top-up-net", "mobile" -> topUpNet;
            default -> fallback;
        };
    }
}
