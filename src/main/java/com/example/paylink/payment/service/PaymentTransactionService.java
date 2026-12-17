package com.example.paylink.payment.service;

import com.example.paylink.AccountsAndWallet.dto.AgentResponse;
import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.exception.AccountNotFoundException;
import com.example.paylink.AccountsAndWallet.service.AgentAccountService;
import com.example.paylink.AccountsAndWallet.service.CustomerAccountService;
import com.example.paylink.AccountsAndWallet.service.PaymentWalletService;
import com.example.paylink.AccountsAndWallet.service.WalletLedgerService;
import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import com.example.paylink.fraud.service.FraudCheckService;
import com.example.paylink.notification.event.PaymentOutcomeEvent;
import com.example.paylink.notification.model.NotificationOutcomeType;
import com.example.paylink.payment.config.PaymentProperties;
import com.example.paylink.payment.dto.request.CreatePaymentRequest;
import com.example.paylink.payment.enums.PaymentStatus;
import com.example.paylink.payment.exception.DuplicatePaymentRequestException;
import com.example.paylink.payment.exception.InvalidPaymentTransitionException;
import com.example.paylink.payment.exception.PaymentNotFoundException;
import com.example.paylink.payment.integration.biller.BillerPaymentRequest;
import com.example.paylink.payment.integration.biller.BillerPaymentResult;
import com.example.paylink.payment.integration.catalog.PaymentCatalogPort;
import com.example.paylink.payment.integration.catalog.PaymentCatalogServiceInfo;
import com.example.paylink.payment.integration.fees.PaymentFeePort;
import com.example.paylink.payment.model.IdempotencyRecord;
import com.example.paylink.payment.model.Payment;
import com.example.paylink.payment.repository.PaymentRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owns the transactional phases of payment processing. Keeping each phase in its own transaction
 * (prepare → hold → external biller call outside any transaction → apply result) guarantees that
 * wallet holds are committed before the biller is called, that payment transitions are protected
 * by pessimistic locks, and that a duplicate idempotency key can never leave a half-written
 * payment or a double charge behind. Ledger movements use deterministic event references
 * ({@code HOLD:/FINAL:/RELEASE:/FEE:/COMM:} + payment reference) so every financial step is
 * idempotent at the Accounts and Wallet ledger as well.
 */
@Service
public class PaymentTransactionService {

    private static final Logger log = LoggerFactory.getLogger(PaymentTransactionService.class);

    static final String ACTOR_PAYMENT_SYSTEM = "PAYMENT_SYSTEM";
    static final String ACTOR_BILLER_INTEGRATION = "BILLER_INTEGRATION";
    static final String ACTOR_FRAUD_CHECKS = "FRAUD_CHECKS";
    static final String ACTOR_ACCOUNTS = "ACCOUNTS_AND_WALLET";

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final PaymentRepository paymentRepository;
    private final PaymentLifecycleService lifecycleService;
    private final PaymentCatalogPort catalogPort;
    private final PaymentFeePort feePort;
    private final CustomerAccountService customerAccountService;
    private final AgentAccountService agentAccountService;
    private final PaymentWalletService paymentWalletService;
    private final WalletLedgerService walletLedgerService;
    private final FraudCheckService fraudCheckService;
    private final ApplicationEventPublisher eventPublisher;
    private final PaymentProperties paymentProperties;

    public PaymentTransactionService(
            PaymentRepository paymentRepository,
            PaymentLifecycleService lifecycleService,
            PaymentCatalogPort catalogPort,
            PaymentFeePort feePort,
            CustomerAccountService customerAccountService,
            AgentAccountService agentAccountService,
            PaymentWalletService paymentWalletService,
            WalletLedgerService walletLedgerService,
            FraudCheckService fraudCheckService,
            ApplicationEventPublisher eventPublisher,
            PaymentProperties paymentProperties) {
        this.paymentRepository = paymentRepository;
        this.lifecycleService = lifecycleService;
        this.catalogPort = catalogPort;
        this.feePort = feePort;
        this.customerAccountService = customerAccountService;
        this.agentAccountService = agentAccountService;
        this.paymentWalletService = paymentWalletService;
        this.walletLedgerService = walletLedgerService;
        this.fraudCheckService = fraudCheckService;
        this.eventPublisher = eventPublisher;
        this.paymentProperties = paymentProperties;
    }

    /**
     * Result of the prepare phase. When {@code callBiller} is true the caller must hold funds,
     * move the payment to {@code SENT_TO_BILLER} and invoke the biller outside any transaction.
     * When false, {@code payment} is either an idempotent replay or a persisted REJECTED payment.
     */
    public record PreparedPayment(Payment payment, BillerPaymentRequest billerRequest, boolean callBiller) {
    }

    /**
     * Validates the request against the catalog, accounts, fees and fraud contracts, then
     * persists the payment as INITIATED (or as REJECTED when fraud/agent checks fail, so the
     * attempt is counted by the velocity rule). No money moves in this phase.
     */
    @Transactional
    public PreparedPayment preparePayment(CreatePaymentRequest request) {
        validateRequest(request);

        String customerId = request.customerId().trim();
        String idempotencyKey = request.idempotencyKey().trim();
        String billerId = request.billerId().trim();
        String serviceId = request.billerServiceId().trim();
        String agentId = blankToNull(request.agentId());
        String inquiryId = blankToNull(request.billInquiryId());
        BigDecimal principal = scale(request.principalAmount());
        String currency = request.currency().trim().toUpperCase();

        Optional<Payment> existing = paymentRepository.findByCustomerIdAndIdempotencyKey(customerId, idempotencyKey);
        if (existing.isPresent()) {
            assertSameRequest(existing.get(), request);
            return new PreparedPayment(existing.get(), null, false);
        }

        PaymentCatalogServiceInfo service = catalogPort.validateServiceAndAmount(billerId, serviceId, principal);
        catalogPort.validateCustomerInputs(billerId, serviceId, request.customerInputs());
        if (inquiryId != null && !catalogPort.isInquirySupported(billerId, serviceId)) {
            throw new IllegalArgumentException("Bill inquiry is not supported by this service");
        }

        CustomerResponse customer;
        try {
            customer = customerAccountService.getCustomerById(customerId);
        } catch (AccountNotFoundException ex) {
            throw new IllegalArgumentException("Customer not found: " + customerId);
        }

        String walletId = customer.walletId();
        boolean agentBlocked = false;
        if (agentId != null) {
            AgentResponse agent;
            try {
                agent = agentAccountService.getAgentById(agentId);
            } catch (AccountNotFoundException ex) {
                throw new IllegalArgumentException("Agent not found: " + agentId);
            }
            agentBlocked = agentAccountService.isAgentBlocked(agentId);
            // Agent terminal flow: the agent's wallet funds the payment and receives commission.
            walletId = agent.walletId();
        }
        if (walletId == null || walletId.isBlank()) {
            throw new IllegalArgumentException("Payer wallet not found");
        }

        // The fee is always calculated server-side; any client-supplied fee is ignored.
        BigDecimal fee = feePort.quote(service.billerId(), service, principal).serviceFee();
        BigDecimal total = scale(principal.add(fee));

        String rejectReason = null;
        String rejectActor = null;
        if (agentBlocked) {
            rejectReason = "Agent account is blocked";
            rejectActor = ACTOR_ACCOUNTS;
        } else {
            // Fraud checks run before the payment is persisted (and long before any hold), so
            // velocity counts only prior attempts; rejected attempts are persisted below.
            FraudCheckResult fraud = fraudCheckService.checkFraud(new FraudCheckRequest(customerId, principal));
            if (!fraud.allowed()) {
                rejectReason = "Fraud/limit check failed: " + fraud.reason();
                rejectActor = ACTOR_FRAUD_CHECKS;
            }
        }

        String fingerprint = IdempotencyRecord.fingerprint(
                customerId, agentId, billerId, serviceId, inquiryId, principal, currency,
                request.customerInputs());
        Payment payment = new Payment(
                customerId, agentId, walletId, service.billerId(), service.billerName(),
                service.serviceId(), service.serviceName(), inquiryId,
                principal, fee, total, currency, idempotencyKey,
                IdempotencyRecord.serializeInputs(request.customerInputs()), fingerprint);
        Payment saved = paymentRepository.saveAndFlush(payment);
        lifecycleService.recordInitialState(saved, agentId != null ? agentId : customerId);

        if (rejectReason != null) {
            Payment rejected = lifecycleService.transitionPayment(
                    saved.getPaymentId(), PaymentStatus.REJECTED, rejectReason, rejectActor);
            publishOutcomeIfFinal(rejected);
            return new PreparedPayment(rejected, null, false);
        }

        BillerPaymentRequest billerRequest = new BillerPaymentRequest(
                saved.getReference(), service.billerId(), service.serviceId(),
                principal, currency, request.customerInputs());
        return new PreparedPayment(saved, billerRequest, true);
    }

    /**
     * Atomically places the wallet hold and moves the payment INITIATED → FUNDS_HELD →
     * SENT_TO_BILLER under a row lock. If the hold fails (for example insufficient balance under
     * concurrent spending) the transaction rolls back and no held money is left behind; the
     * caller then rejects the payment in a fresh transaction.
     */
    @Transactional
    public Payment holdFundsAndSend(String paymentId) {
        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found: " + paymentId));
        if (payment.getState() != PaymentStatus.INITIATED) {
            return payment;
        }
        paymentWalletService.holdFunds(
                payment.getWalletId(),
                payment.getTotalAmount(),
                payment.getCurrency(),
                payment.getPaymentId(),
                payment.getReference(),
                "HOLD:" + payment.getReference(),
                "Hold funds for bill payment " + payment.getReference());
        lifecycleService.transitionPayment(paymentId, PaymentStatus.FUNDS_HELD,
                "Funds held before biller call", ACTOR_PAYMENT_SYSTEM);
        return lifecycleService.transitionPayment(paymentId, PaymentStatus.SENT_TO_BILLER,
                "Payment sent to biller", ACTOR_PAYMENT_SYSTEM);
    }

    /** Moves an INITIATED payment to REJECTED (insufficient funds / hold failure) and notifies. */
    @Transactional
    public Payment rejectPayment(String paymentId, String reason) {
        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found: " + paymentId));
        if (payment.getState() == PaymentStatus.INITIATED) {
            payment = lifecycleService.transitionPayment(
                    paymentId, PaymentStatus.REJECTED, reason, ACTOR_PAYMENT_SYSTEM);
            publishOutcomeIfFinal(payment);
        }
        return payment;
    }

    /**
     * Applies a biller result (synchronous response, asynchronous callback or status re-query)
     * under a row lock, so duplicate callbacks and concurrent retries cannot double-complete,
     * double-charge or double-refund. Terminal payments ignore late results.
     */
    @Transactional
    public Payment applyBillerResult(String paymentId, BillerPaymentResult result) {
        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found: " + paymentId));
        if (isTerminal(payment.getState())) {
            log.info("Ignoring duplicate or late biller result for payment {} in terminal state {}",
                    payment.getReference(), payment.getState());
            return payment;
        }
        if (payment.getState() == PaymentStatus.INITIATED || payment.getState() == PaymentStatus.FUNDS_HELD) {
            throw new InvalidPaymentTransitionException(
                    "Biller result cannot be applied in state " + payment.getState());
        }

        payment.recordBillerResponse(result.billerReference(), result.responseCode(), result.message());
        Payment current = payment;
        switch (result.status()) {
            case COMPLETED -> current = completePayment(paymentId, result.message());
            case FAILED -> current = failAndRefund(paymentId, result.message());
            case ACCEPTED -> {
                if (current.getState() == PaymentStatus.UNKNOWN) {
                    scheduleNextRetryOrLeaveForReconciliation(current);
                }
                // SENT_TO_BILLER + ACCEPTED: async biller will call back; nothing to do yet.
            }
            case TIMEOUT -> {
                if (current.getState() == PaymentStatus.SENT_TO_BILLER) {
                    current = lifecycleService.transitionPayment(paymentId, PaymentStatus.UNKNOWN,
                            "Biller timeout: payment outcome is unknown", ACTOR_BILLER_INTEGRATION);
                }
                scheduleNextRetryOrLeaveForReconciliation(current);
            }
        }
        return paymentRepository.saveAndFlush(current);
    }

    private Payment completePayment(String paymentId, String message) {
        Payment payment = lifecycleService.transitionPayment(paymentId, PaymentStatus.COMPLETED,
                message == null || message.isBlank() ? "Biller confirmed payment" : message,
                ACTOR_BILLER_INTEGRATION);
        payment.clearNextRetry();

        paymentWalletService.completeHold(
                payment.getWalletId(),
                payment.getTotalAmount(),
                payment.getCurrency(),
                payment.getPaymentId(),
                payment.getReference(),
                "FINAL:" + payment.getReference(),
                "Finalize held funds for completed payment " + payment.getReference());

        BigDecimal fee = payment.getServiceFee();
        if (fee != null && fee.compareTo(ZERO) > 0) {
            boolean agentFlow = payment.getAgentId() != null;
            BigDecimal commission = agentFlow ? feePort.calculateAgentCommission(fee) : ZERO;
            BigDecimal platformShare = feePort.calculatePlatformShare(fee, commission);
            if (platformShare.compareTo(ZERO) > 0) {
                walletLedgerService.creditPlatformFee(
                        platformShare,
                        payment.getCurrency(),
                        payment.getPaymentId(),
                        payment.getReference(),
                        "FEE:" + payment.getReference(),
                        "Service fee income for payment " + payment.getReference());
            }
            if (commission.compareTo(ZERO) > 0) {
                // Only now that the payment completed: credit the assisting agent's wallet.
                walletLedgerService.creditCommission(
                        payment.getWalletId(),
                        commission,
                        payment.getCurrency(),
                        payment.getPaymentId(),
                        payment.getReference(),
                        "COMM:" + payment.getReference(),
                        "Agent commission for payment " + payment.getReference());
            }
        }
        publishOutcomeIfFinal(payment);
        return payment;
    }

    private Payment failAndRefund(String paymentId, String message) {
        Payment payment = lifecycleService.transitionPayment(paymentId, PaymentStatus.FAILED,
                message == null || message.isBlank() ? "Biller rejected payment" : message,
                ACTOR_BILLER_INTEGRATION);
        payment.clearNextRetry();
        paymentWalletService.releaseHold(
                payment.getWalletId(),
                payment.getTotalAmount(),
                payment.getCurrency(),
                payment.getPaymentId(),
                payment.getReference(),
                "RELEASE:" + payment.getReference(),
                "FAILED",
                "Release held funds after failed payment " + payment.getReference());
        payment = lifecycleService.transitionPayment(paymentId, PaymentStatus.REFUNDED,
                "Held funds released to wallet", ACTOR_PAYMENT_SYSTEM);
        publishOutcomeIfFinal(payment);
        return payment;
    }

    private void scheduleNextRetryOrLeaveForReconciliation(Payment payment) {
        int next = payment.getRetryCount() + 1;
        if (next > paymentProperties.getMaxUnknownRetries()) {
            // Re-query budget exhausted: remain UNKNOWN for reconciliation, never auto-refund.
            payment.clearNextRetry();
            return;
        }
        payment.markRetryScheduled(LocalDateTime.now().plus(paymentProperties.retryDelayForAttempt(next)));
    }

    /**
     * Publishes the public outcome event inside the current transaction (the notification
     * listener is AFTER_COMMIT). Only definitive outcomes are published: COMPLETED, REFUNDED
     * and REJECTED. UNKNOWN/SENT_TO_BILLER payments never trigger a customer outcome message.
     */
    private void publishOutcomeIfFinal(Payment payment) {
        PaymentStatus state = payment.getState();
        if (!isTerminal(state)) {
            return;
        }
        NotificationOutcomeType outcome = state == PaymentStatus.COMPLETED
                ? NotificationOutcomeType.PAYMENT_COMPLETED
                : NotificationOutcomeType.PAYMENT_FAILED;
        String billerName = payment.getBillerName() == null || payment.getBillerName().isBlank()
                ? payment.getBillerId()
                : payment.getBillerName();
        try {
            eventPublisher.publishEvent(new PaymentOutcomeEvent(
                    UUID.randomUUID().toString(),
                    payment.getPaymentId(),
                    payment.getReference(),
                    payment.getCustomerId(),
                    billerName,
                    payment.getTotalAmount(),
                    payment.getCurrency(),
                    outcome,
                    state == PaymentStatus.COMPLETED ? null : payment.getFailureReason(),
                    Instant.now()));
        } catch (RuntimeException ex) {
            log.warn("Failed to publish payment outcome event for {}", payment.getReference(), ex);
        }
    }

    /**
     * Rejects reusing an idempotency key with different business data. Identical requests
     * (including an originally rejected payment) replay the stored original result.
     */
    public void assertSameRequest(Payment existing, CreatePaymentRequest request) {
        String candidate = IdempotencyRecord.fingerprint(
                request.customerId(),
                blankToNull(request.agentId()),
                request.billerId(),
                request.billerServiceId(),
                blankToNull(request.billInquiryId()),
                scale(request.principalAmount()),
                request.currency(),
                request.customerInputs());
        boolean same = existing.getRequestFingerprint() != null
                ? existing.getRequestFingerprint().equals(candidate)
                : sameBusinessFields(existing, request);
        if (!same) {
            throw new DuplicatePaymentRequestException(
                    "Idempotency key '" + existing.getIdempotencyKey()
                            + "' was already used with different payment request data");
        }
    }

    private boolean sameBusinessFields(Payment existing, CreatePaymentRequest request) {
        return existing.getPrincipalAmount().compareTo(scale(request.principalAmount())) == 0
                && existing.getBillerId().equals(request.billerId().trim())
                && existing.getBillerServiceId().equals(request.billerServiceId().trim())
                && existing.getCurrency().equalsIgnoreCase(request.currency().trim())
                && java.util.Objects.equals(existing.getAgentId(), blankToNull(request.agentId()))
                && java.util.Objects.equals(existing.getBillInquiryId(), blankToNull(request.billInquiryId()));
    }

    static boolean isTerminal(PaymentStatus state) {
        return state == PaymentStatus.COMPLETED
                || state == PaymentStatus.REJECTED
                || state == PaymentStatus.REFUNDED;
    }

    private void validateRequest(CreatePaymentRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Request is required");
        }
        requireText(request.customerId(), "Customer ID is required");
        requireText(request.billerId(), "Biller ID is required");
        requireText(request.billerServiceId(), "Biller service ID is required");
        requireText(request.currency(), "Currency is required");
        requireText(request.idempotencyKey(), "Idempotency key is required");
        if (request.principalAmount() == null || request.principalAmount().signum() <= 0) {
            throw new IllegalArgumentException("Principal amount must be greater than zero");
        }
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_EVEN);
    }
}
