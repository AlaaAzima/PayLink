package com.example.paylink.payment.service;

import com.example.paylink.payment.dto.request.CreatePaymentRequest;
import com.example.paylink.payment.dto.response.PaymentResponse;
import com.example.paylink.payment.exception.PaymentNotFoundException;
import com.example.paylink.payment.integration.catalog.PaymentCatalogPort;
import com.example.paylink.payment.integration.fees.PaymentFeeCalculator;
import com.example.paylink.payment.model.Payment;
import com.example.paylink.payment.repository.PaymentRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;

@Service
public class PaymentServiceImpl implements PaymentService {
    private final PaymentRepository paymentRepository;
    private final PaymentLifecycleService lifecycleService;
    private final PaymentCatalogPort catalogPort;
    private final PaymentFeeCalculator feeCalculator;

    public PaymentServiceImpl(PaymentRepository paymentRepository, PaymentLifecycleService lifecycleService,
                              PaymentCatalogPort catalogPort, PaymentFeeCalculator feeCalculator) {
        this.paymentRepository = paymentRepository;
        this.lifecycleService = lifecycleService;
        this.catalogPort = catalogPort;
        this.feeCalculator = feeCalculator;
    }

    @Override
    @Transactional
    public PaymentResponse createPayment(CreatePaymentRequest request) {
        var service = catalogPort.validateServiceAndAmount(request.billerId(), request.billerServiceId(), request.principalAmount());
        catalogPort.validateCustomerInputs(request.billerId(), request.billerServiceId(), request.customerInputs());
        if (request.billInquiryId() != null && !catalogPort.isInquirySupported(request.billerId(), request.billerServiceId())) {
            throw new IllegalArgumentException("Bill inquiry is not supported by this service");
        }
        BigDecimal calculatedFee = feeCalculator.calculate(request.billerId(), service, request.principalAmount());
        BigDecimal total = request.principalAmount().add(calculatedFee);
        var existing = paymentRepository.findByCustomerIdAndIdempotencyKey(request.customerId(), request.idempotencyKey());
        if (existing.isPresent()) {
            Payment p = existing.get();
            if (p.getPrincipalAmount().compareTo(request.principalAmount()) != 0
                || p.getServiceFee().compareTo(calculatedFee) != 0
                || !p.getBillerId().equals(request.billerId())
                || !p.getBillerServiceId().equals(request.billerServiceId())) {
                throw new IllegalArgumentException("Idempotency key was already used with different payment data");
            }
            return PaymentResponse.from(p);
        }
        Payment payment = new Payment(request.customerId(), request.agentId(), request.billerId(),
            request.billerServiceId(), request.billInquiryId(), request.principalAmount(),
            calculatedFee, total, request.currency(), request.idempotencyKey());
        Payment saved = paymentRepository.saveAndFlush(payment);
        lifecycleService.recordInitialState(saved, request.customerId());
        return PaymentResponse.from(saved);
    }

    @Override @Transactional
    public PaymentResponse getPaymentById(String paymentId) {
        return PaymentResponse.from(paymentRepository.findById(paymentId)
            .orElseThrow(() -> new PaymentNotFoundException("Payment not found: " + paymentId)));
    }
    @Override @Transactional
    public PaymentResponse getPaymentByReference(String reference) {
        return PaymentResponse.from(paymentRepository.findByReference(reference)
            .orElseThrow(() -> new PaymentNotFoundException("Payment not found for reference: " + reference)));
    }
}
