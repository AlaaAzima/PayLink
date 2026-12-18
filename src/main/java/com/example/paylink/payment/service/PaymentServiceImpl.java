package com.example.paylink.payment.service;

import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.exception.AccountNotFoundException;
import com.example.paylink.AccountsAndWallet.service.CustomerAccountService;
import com.example.paylink.AccountsAndWallet.service.PaymentWalletService;
import com.example.paylink.payment.dto.request.BillInquiryRequest;
import com.example.paylink.payment.dto.request.CreatePaymentRequest;
import com.example.paylink.payment.dto.response.BillInquiryResponse;
import com.example.paylink.payment.dto.response.PaymentResponse;
import com.example.paylink.payment.dto.response.PaymentTransitionResponse;
import com.example.paylink.payment.config.PaymentProperties;
import com.example.paylink.payment.enums.PaymentStatus;
import com.example.paylink.payment.exception.DuplicatePaymentRequestException;
import com.example.paylink.payment.exception.InvalidPaymentTransitionException;
import com.example.paylink.payment.exception.PaymentNotFoundException;
import com.example.paylink.payment.integration.biller.BillerInquiryResult;
import com.example.paylink.payment.integration.biller.BillerPaymentPort;
import com.example.paylink.payment.integration.biller.BillerPaymentRequest;
import com.example.paylink.payment.integration.biller.BillerPaymentResult;
import com.example.paylink.payment.integration.catalog.PaymentCatalogPort;
import com.example.paylink.payment.integration.catalog.PaymentCatalogServiceInfo;
import com.example.paylink.payment.integration.fees.FeeQuote;
import com.example.paylink.payment.integration.fees.PaymentFeePort;
import com.example.paylink.payment.model.IdempotencyRecord;
import com.example.paylink.payment.model.Payment;
import com.example.paylink.payment.repository.PaymentRepository;
import com.example.paylink.payment.repository.PaymentStateTransitionRepository;
import jakarta.annotation.PreDestroy;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Payment Processing orchestrator. It coordinates the public contracts of the catalog, accounts,
 * fees, fraud and biller integration modules through transactional phases owned by
 * {@link PaymentTransactionService}; the external biller call deliberately happens outside any
 * database transaction, between the committed hold phase and the committed result phase. A
 * duplicate idempotency key returns the original payment instead of charging twice.
 */
@Service
public class PaymentServiceImpl implements PaymentService, PaymentSettlementReader {

    private static final Logger log = LoggerFactory.getLogger(PaymentServiceImpl.class);

    private final PaymentRepository paymentRepository;
    private final PaymentStateTransitionRepository transitionRepository;
    private final PaymentCatalogPort catalogPort;
    private final PaymentFeePort feePort;
    private final BillerPaymentPort billerPaymentPort;
    private final PaymentTransactionService transactionService;
    private final CustomerAccountService customerAccountService;
    private final PaymentWalletService paymentWalletService;
    private final PaymentProperties paymentProperties;
    private final ExecutorService billerCallExecutor = Executors.newVirtualThreadPerTaskExecutor();

    public PaymentServiceImpl(PaymentRepository paymentRepository,
                              PaymentStateTransitionRepository transitionRepository,
                              PaymentCatalogPort catalogPort,
                              PaymentFeePort feePort,
                              BillerPaymentPort billerPaymentPort,
                              PaymentTransactionService transactionService,
                              CustomerAccountService customerAccountService,
                              PaymentWalletService paymentWalletService,
                              PaymentProperties paymentProperties) {
        this.paymentRepository = paymentRepository;
        this.transitionRepository = transitionRepository;
        this.catalogPort = catalogPort;
        this.feePort = feePort;
        this.billerPaymentPort = billerPaymentPort;
        this.transactionService = transactionService;
        this.customerAccountService = customerAccountService;
        this.paymentWalletService = paymentWalletService;
        this.paymentProperties = paymentProperties;
    }

    @Override
    public PaymentResponse createPayment(CreatePaymentRequest request) {
        PaymentTransactionService.PreparedPayment prepared;
        try {
            prepared = transactionService.preparePayment(request);
        } catch (DataIntegrityViolationException ex) {
            // A concurrent duplicate lost the unique (customer_id, idempotency_key) race.
            // Return the winning payment after verifying it carries the same request data.
            Payment existing = awaitConcurrentWinner(request, ex);
            transactionService.assertSameRequest(existing, request);
            return PaymentResponse.from(existing);
        }

        if (!prepared.callBiller()) {
            // Idempotent replay or persisted REJECTED (fraud/agent check): nothing else to do.
            return PaymentResponse.from(prepared.payment());
        }

        Payment payment = prepared.payment();
        String paymentId = payment.getPaymentId();

        Payment sent;
        try {
            if (!paymentWalletService.hasAvailableFunds(payment.getWalletId(), payment.getTotalAmount())) {
                return PaymentResponse.from(
                        transactionService.rejectPayment(paymentId, "Insufficient available balance"));
            }
            sent = transactionService.holdFundsAndSend(paymentId);
        } catch (RuntimeException ex) {
            log.warn("Wallet hold failed for payment {}", payment.getReference(), ex);
            return PaymentResponse.from(transactionService.rejectPayment(
                    paymentId, "Unable to hold funds: " + rootMessage(ex)));
        }
        if (sent.getState() != PaymentStatus.SENT_TO_BILLER) {
            return PaymentResponse.from(sent);
        }

        BillerPaymentResult result;
        try {
            result = callBillerWithTimeout(prepared.billerRequest());
        } catch (RuntimeException ex) {
            // A biller integration failure must never be guessed as success or failure.
            log.warn("Biller call failed for payment {}; treating as timeout", sent.getReference(), ex);
            result = BillerPaymentResult.timeout(
                    null, "BILLER_ERROR", "Biller call failed: " + rootMessage(ex));
        }
        return PaymentResponse.from(transactionService.applyBillerResult(paymentId, result));
    }

    @PreDestroy
    void shutdownBillerExecutor() {
        billerCallExecutor.close();
    }

    /**
     * A live biller is an untrusted network boundary. The payment transaction must not wait
     * indefinitely while the wallet hold is already committed; a timeout is normalized to
     * UNKNOWN so the retry/reconciliation rules retain ownership of the held funds.
     */
    private BillerPaymentResult callBillerWithTimeout(BillerPaymentRequest request) {
        CompletableFuture<BillerPaymentResult> call =
                CompletableFuture.supplyAsync(() -> billerPaymentPort.pay(request), billerCallExecutor);
        try {
            return call.get(paymentProperties.getBillerTimeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException ex) {
            call.cancel(true);
            return BillerPaymentResult.timeout(
                    null, "BILLER_TIMEOUT", "Biller did not answer within "
                            + paymentProperties.getBillerTimeout().toSeconds() + " seconds");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return BillerPaymentResult.timeout(null, "BILLER_INTERRUPTED",
                    "Biller call was interrupted");
        } catch (Exception ex) {
            throw new IllegalStateException("Biller call failed", ex);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentResponse getPaymentById(String paymentId) {
        return PaymentResponse.from(paymentRepository.findById(paymentId)
            .orElseThrow(() -> new PaymentNotFoundException("Payment not found: " + paymentId)));
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentResponse getPaymentByReference(String reference) {
        return PaymentResponse.from(paymentRepository.findByReference(reference)
            .orElseThrow(() -> new PaymentNotFoundException("Payment not found for reference: " + reference)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PaymentTransitionResponse> getPaymentHistory(String paymentId) {
        if (!paymentRepository.existsById(paymentId)) {
            throw new PaymentNotFoundException("Payment not found: " + paymentId);
        }
        return transitionRepository.findByPayment_PaymentIdOrderByOccurredAtAsc(paymentId).stream()
                .map(t -> new PaymentTransitionResponse(
                        t.getTransitionId(), t.getFromState(), t.getToState(),
                        t.getReason(), t.getActorId(), t.getOccurredAt()))
                .toList();
    }

    @Override
    public BillInquiryResponse inquireBill(BillInquiryRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Request is required");
        }
        String customerId = requireText(request.customerId(), "Customer ID is required");
        String billerId = requireText(request.billerId(), "Biller ID is required");
        String serviceId = requireText(request.billerServiceId(), "Biller service ID is required");

        CustomerResponse customer;
        try {
            customer = customerAccountService.getCustomerById(customerId);
        } catch (AccountNotFoundException ex) {
            throw new IllegalArgumentException("Customer not found: " + customerId);
        }
        if (customerAccountService.isCustomerBlocked(customer.customerId())) {
            throw new IllegalArgumentException("Customer account is blocked");
        }

        PaymentCatalogServiceInfo service = catalogPort.getService(billerId, serviceId);
        catalogPort.validateCustomerInputs(billerId, serviceId, request.customerInputs());
        BillerInquiryResult inquiry = billerPaymentPort.inquire(billerId, serviceId, request.customerInputs());
        if (inquiry == null || !inquiry.supported()) {
            throw new IllegalArgumentException(inquiry == null
                    ? "Bill inquiry is not supported by this service"
                    : inquiry.message());
        }
        BigDecimal principal = scale(inquiry.principalAmount());
        // Re-validate the quoted amount against the catalog limits before quoting the fee.
        catalogPort.validateServiceAndAmount(billerId, serviceId, principal);
        FeeQuote quote = feePort.quote(service.billerId(), service, principal);
        String currency = inquiry.currency() == null || inquiry.currency().isBlank()
                ? "EGP"
                : inquiry.currency().trim().toUpperCase();
        return new BillInquiryResponse(
                billerId, serviceId, principal, quote.serviceFee(),
                scale(principal.add(quote.serviceFee())), currency,
                inquiry.billerReference(), inquiry.message());
    }

    @Override
    public PaymentResponse handleBillerCallback(
            String reference, boolean success, String billerReference, String code, String message) {
        Payment payment = paymentRepository.findByReference(reference)
                .orElseThrow(() -> new PaymentNotFoundException(
                        "Payment not found for reference: " + reference));
        if (PaymentTransactionService.isTerminal(payment.getState())) {
            // Duplicate or late callback: the original outcome stands (Hard Case #6).
            log.info("Ignoring duplicate callback for payment {} in state {}",
                    reference, payment.getState());
            return PaymentResponse.from(payment);
        }
        if (payment.getState() != PaymentStatus.SENT_TO_BILLER
                && payment.getState() != PaymentStatus.UNKNOWN) {
            throw new InvalidPaymentTransitionException(
                    "Biller callback cannot be applied in state " + payment.getState());
        }
        BillerPaymentResult result = success
                ? BillerPaymentResult.completed(
                        billerReference,
                        code == null || code.isBlank() ? "CALLBACK_OK" : code,
                        message == null || message.isBlank() ? "Biller callback confirmed" : message)
                : BillerPaymentResult.failed(
                        billerReference,
                        code == null || code.isBlank() ? "CALLBACK_FAILED" : code,
                        message == null || message.isBlank() ? "Biller callback failed" : message);
        return PaymentResponse.from(transactionService.applyBillerResult(payment.getPaymentId(), result));
    }

    @Override
    public PaymentResponse retryUnknownPayment(String reference) {
        Payment payment = paymentRepository.findByReference(reference)
                .orElseThrow(() -> new PaymentNotFoundException(
                        "Payment not found for reference: " + reference));
        if (payment.getState() != PaymentStatus.UNKNOWN) {
            return PaymentResponse.from(payment);
        }
        BillerPaymentResult result;
        try {
            result = billerPaymentPort.queryStatus(toBillerRequest(payment));
        } catch (RuntimeException ex) {
            log.warn("Status inquiry failed for payment {}", reference, ex);
            result = BillerPaymentResult.timeout(
                    null, "STATUS_ERROR", "Status inquiry failed: " + rootMessage(ex));
        }
        return PaymentResponse.from(transactionService.applyBillerResult(payment.getPaymentId(), result));
    }

    @Override
    public void retryDueUnknownPayments() {
        List<Payment> due = paymentRepository.findByStateAndNextRetryAtLessThanEqual(
                PaymentStatus.UNKNOWN, LocalDateTime.now());
        for (Payment payment : due) {
            try {
                retryUnknownPayment(payment.getReference());
            } catch (RuntimeException ex) {
                log.error("Scheduled UNKNOWN re-query failed for payment {}", payment.getReference(), ex);
            }
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PaymentSettlementSnapshot> findSettlementPayment(
            String paymentReference, String billerId) {
        return paymentRepository.findByReferenceAndBillerId(paymentReference, billerId)
                .map(p -> new PaymentSettlementSnapshot(
                        p.getReference(), p.getBillerReference(), p.getBillerId(),
                        p.getPrincipalAmount(), p.getCurrency(), p.getState(), p.getCreatedAt()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PaymentSettlementSnapshot> findPaymentsForBillerBetween(
            String billerId, LocalDateTime startInclusive, LocalDateTime endExclusive) {
        return paymentRepository
                .findByBillerIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                        billerId, startInclusive, endExclusive)
                .stream()
                .map(p -> new PaymentSettlementSnapshot(
                        p.getReference(), p.getBillerReference(), p.getBillerId(),
                        p.getPrincipalAmount(), p.getCurrency(), p.getState(), p.getCreatedAt()))
                .toList();
    }

    private BillerPaymentRequest toBillerRequest(Payment payment) {
        Map<String, String> inputs = IdempotencyRecord.parseInputs(payment.getCustomerInputs());
        return new BillerPaymentRequest(
                payment.getReference(),
                payment.getBillerId(),
                payment.getBillerServiceId(),
                payment.getPrincipalAmount(),
                payment.getCurrency(),
                inputs);
    }

    /**
     * Resolves the original payment for a concurrent duplicate idempotency key. The unique index
     * rejects the second insert; this waits briefly for the winning request to finish its hold
     * and (for synchronous billers) reach its result before returning the replay.
     */
    private Payment awaitConcurrentWinner(CreatePaymentRequest request, RuntimeException original) {
        String customerId = request.customerId().trim();
        String idempotencyKey = request.idempotencyKey().trim();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        Payment existing = null;
        while (System.nanoTime() < deadline) {
            existing = paymentRepository
                    .findByCustomerIdAndIdempotencyKey(customerId, idempotencyKey)
                    .orElse(null);
            if (existing == null) {
                sleepQuietly(25);
                continue;
            }
            PaymentStatus state = existing.getState();
            if (state == PaymentStatus.INITIATED || state == PaymentStatus.FUNDS_HELD) {
                sleepQuietly(25);
                continue;
            }
            if (state == PaymentStatus.SENT_TO_BILLER) {
                // Give a fast synchronous biller a short window to finalize; an asynchronous
                // biller legitimately remains SENT_TO_BILLER awaiting its callback.
                long graceDeadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(750);
                while (System.nanoTime() < graceDeadline
                        && existing.getState() == PaymentStatus.SENT_TO_BILLER) {
                    sleepQuietly(25);
                    existing = paymentRepository
                            .findByCustomerIdAndIdempotencyKey(customerId, idempotencyKey)
                            .orElse(existing);
                }
            }
            return existing;
        }
        if (existing != null) {
            return existing;
        }
        throw new DuplicatePaymentRequestException(
                "Concurrent payment creation failed for idempotency key '" + idempotencyKey + "'");
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_EVEN);
    }

    private static String rootMessage(Throwable ex) {
        Throwable t = ex;
        while (t.getCause() != null && t.getCause() != t) {
            t = t.getCause();
        }
        return t.getMessage() == null ? ex.getClass().getSimpleName() : t.getMessage();
    }
}
