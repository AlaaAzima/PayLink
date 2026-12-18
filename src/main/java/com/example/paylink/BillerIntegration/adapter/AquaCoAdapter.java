package com.example.paylink.BillerIntegration.adapter;

import com.example.paylink.BillerIntegration.config.BillerIntegrationProperties;
import com.example.paylink.BillerIntegration.dto.AdapterInquiryResult;
import com.example.paylink.BillerIntegration.dto.AdapterPaymentResult;
import com.example.paylink.BillerIntegration.dto.BillerOutcome;
import com.example.paylink.BillerIntegration.dto.BillerPaymentRequest;
import com.example.paylink.BillerIntegration.exception.BillerIntegrationException;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.Map;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;
import java.io.StringReader;

@Component
public class AquaCoAdapter extends AbstractHttpBillerAdapter {
    public AquaCoAdapter(BillerIntegrationProperties properties, ObjectMapper mapper) {
        super(properties, mapper, properties.getAquaco().getBaseUrl());
    }
    @Override public boolean supports(String billerName) { return "AquaCo".equalsIgnoreCase(billerName); }
    @Override public String protocol() { return "SOAP/XML"; }

    @Override
    public AdapterInquiryResult inquire(Map<String, String> inputFields) {
        String account = inputFields.get("accountNumber");
        if (account == null || account.isBlank()) throw new BillerIntegrationException("AquaCo requires accountNumber");
        String xml = "<Envelope><Body><BillInquiry><accountNo>" + escape(account)
                + "</accountNo></BillInquiry></Body></Envelope>";
        Document doc = parse(send("/soap", "POST", "text/xml; charset=utf-8", xml));
        String code = text(doc, "resultCode");
        if (!"00".equals(code)) throw new BillerIntegrationException("AquaCo inquiry failed: " + text(doc, "errorMessage"));
        return new AdapterInquiryResult(text(doc, "billReference"), new BigDecimal(text(doc, "dueAmount")), "Bill found");
    }

    @Override
    public AdapterPaymentResult pay(BillerPaymentRequest request, String callbackUrl) {
        String account = request.inputFields() == null ? "" : request.inputFields().getOrDefault("accountNumber", "");
        String xml = "<Envelope><Body><BillPayment><paymentRef>" + escape(request.paymentReference())
                + "</paymentRef><accountNo>" + escape(account) + "</accountNo><paymentAmount>"
                + request.amount().toPlainString() + "</paymentAmount></BillPayment></Body></Envelope>";
        Document doc = parse(send("/soap", "POST", "text/xml; charset=utf-8", xml));
        String code = text(doc, "resultCode");
        BillerOutcome outcome = "00".equals(code) ? BillerOutcome.SUCCESS : BillerOutcome.FAILED;
        return new AdapterPaymentResult(text(doc, "billerReference"), outcome,
                "00".equals(code) ? "Payment confirmed" : text(doc, "errorMessage"));
    }

    @Override public AdapterPaymentResult queryPayment(String reference) {
        Document doc = parse(send("/soap/status/" + reference, "GET", null, null));
        String code = text(doc, "resultCode");
        BillerOutcome outcome = switch (code) {
            case "00" -> BillerOutcome.SUCCESS;
            case "05", "12" -> BillerOutcome.FAILED;
            default -> BillerOutcome.UNKNOWN;
        };
        return new AdapterPaymentResult(text(doc, "billerReference"), outcome, text(doc, "errorMessage"));
    }

    private Document parse(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        } catch (Exception ex) { throw new BillerIntegrationException("Invalid AquaCo XML response", ex); }
    }
    private String text(Document doc, String tag) {
        var nodes = doc.getElementsByTagName(tag);
        return nodes.getLength() == 0 ? "" : nodes.item(0).getTextContent();
    }
    private String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }
}
