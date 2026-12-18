package com.example.paylink.support.service;

import com.example.paylink.AccountsAndWallet.service.PaymentWalletService;
import com.example.paylink.AccountsAndWallet.service.WalletLedgerService;
import com.example.paylink.audit.service.AuditLogService;
import com.example.paylink.payment.enums.PaymentStatus;
import com.example.paylink.payment.exception.InvalidPaymentTransitionException;
import com.example.paylink.payment.exception.PaymentNotFoundException;
import com.example.paylink.payment.integration.fees.PaymentFeePort;
import com.example.paylink.payment.model.Payment;
import com.example.paylink.payment.repository.PaymentRepository;
import com.example.paylink.payment.service.PaymentLifecycleService;
import com.example.paylink.support.dto.CreateRefundRequest;
import com.example.paylink.support.dto.RefundDecisionRequest;
import com.example.paylink.support.dto.RefundRequestResponse;
import com.example.paylink.support.model.RefundRequestEntity;
import com.example.paylink.support.model.RefundRequestStatus;
import com.example.paylink.support.repository.RefundRequestRepository;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements FR-27: customers can request a refund of a {@code COMPLETED} payment, and a
 * Support Employee can approve or reject it. {@code UNKNOWN} payments can never be refunded.
 */
@Service
public class RefundService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final RefundRequestRepository refundRequestRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentLifecycleService lifecycleService;
    private final PaymentWalletService paymentWalletService;
    private final WalletLedgerService walletLedgerService;
    private final PaymentFeePort feePort;
    private final AuditLogService auditLogService;

    public RefundService(
            RefundRequestRepository refundRequestRepository,
            PaymentRepository paymentRepository,
            PaymentLifecycleService lifecycleService,
            PaymentWalletService paymentWalletService,
            WalletLedgerService walletLedgerService,
            PaymentFeePort feePort,
            AuditLogService auditLogService) {
        this.refundRequestRepository = refundRequestRepository;
        this.paymentRepository = paymentRepository;
        this.lifecycleService = lifecycleService;
        this.paymentWalletService = paymentWalletService;
        this.walletLedgerService = walletLedgerService;
        this.feePort = feePort;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public RefundRequestResponse requestRefund(String paymentId, CreateRefundRequest request) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found: " + paymentId));
        if (!payment.getCustomerId().equals(request.customerId().trim())) {
            throw new IllegalArgumentException("Customer ID does not match payment owner");
        }
        if (payment.getState() != PaymentStatus.COMPLETED) {
            throw new InvalidPaymentTransitionException(
                    "Refund can only be requested for COMPLETED payments (current: "
                            + payment.getState() + ")");
        }
        if (refundRequestRepository.existsByPaymentIdAndStatusIn(
                payment.getPaymentId(),
                List.of(RefundRequestStatus.PENDING, RefundRequestStatus.APPROVED))) {
            throw new IllegalStateException(
                    "An active or approved refund request already exists for payment " + payment.getReference());
        }

        RefundRequestEntity entity = refundRequestRepository.save(new RefundRequestEntity(
                payment.getPaymentId(),
                payment.getReference(),
                payment.getCustomerId(),
                payment.getTotalAmount(),
                request.reason().trim()));

        auditLogService.record(
                request.customerId().trim(), "CUSTOMER", "REFUND_REQUESTED",
                "REFUND_REQUEST", entity.getRefundRequestId(),
                payment.getTotalAmount(), payment.getState().name(), "PENDING", request.reason().trim());

        return toResponse(entity);
    }

    @Transactional(readOnly = true)
    public List<RefundRequestResponse> listRefundRequests(RefundRequestStatus status) {
        List<RefundRequestEntity> items = status == null
                ? refundRequestRepository.findAllByOrderByRequestedAtDesc()
                : refundRequestRepository.findByStatusOrderByRequestedAtDesc(status);
        return items.stream().map(this::toResponse).toList();
    }

    @Transactional
    public RefundRequestResponse approveRefund(String refundRequestId, RefundDecisionRequest request) {
        RefundRequestEntity refundReq = refundRequestRepository.findById(refundRequestId)
                .orElseThrow(() -> new IllegalArgumentException("Refund request not found: " + refundRequestId));
        if (refundReq.getStatus() != RefundRequestStatus.PENDING) {
            throw new IllegalStateException("Refund request is already decided: " + refundReq.getStatus());
        }

        Payment payment = paymentRepository.findByIdForUpdate(refundReq.getPaymentId())
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found: " + refundReq.getPaymentId()));
        if (payment.getState() != PaymentStatus.COMPLETED) {
            throw new InvalidPaymentTransitionException(
                    "Payment must be in COMPLETED state to approve refund (current: " + payment.getState() + ")");
        }

        String supportId = (request.supportId() == null || request.supportId().isBlank())
                ? "SUPPORT" : request.supportId().trim();
        String reason = request.reason().trim();

        paymentWalletService.refundCompletedPayment(
                payment.getWalletId(),
                payment.getTotalAmount(),
                payment.getCurrency(),
                payment.getPaymentId(),
                payment.getReference(),
                "REFUND:" + payment.getReference(),
                payment.getState().name(),
                "Support approved refund for payment " + payment.getReference() + ": " + reason);

        BigDecimal fee = payment.getServiceFee();
        if (fee != null && fee.compareTo(ZERO) > 0) {
            boolean agentFlow = payment.getAgentId() != null;
            BigDecimal commission = agentFlow ? feePort.calculateAgentCommission(fee) : ZERO;
            BigDecimal platformShare = feePort.calculatePlatformShare(fee, commission);
            if (platformShare.compareTo(ZERO) > 0) {
                walletLedgerService.reversePlatformFee(
                        platformShare,
                        payment.getCurrency(),
                        payment.getPaymentId(),
                        payment.getReference(),
                        "FEE_REV:" + payment.getReference(),
                        "Fee reversal for refunded payment " + payment.getReference());
            }
            if (commission.compareTo(ZERO) > 0) {
                walletLedgerService.clawbackCommission(
                        payment.getWalletId(),
                        commission,
                        payment.getCurrency(),
                        payment.getPaymentId(),
                        payment.getReference(),
                        "COMM_CLAWBACK:" + payment.getReference(),
                        "Commission clawback for refunded payment " + payment.getReference());
            }
        }

        lifecycleService.applySupportRefundTransition(payment, "Support refund approved: " + reason, supportId);
        refundReq.approve(supportId, reason);
        RefundRequestEntity saved = refundRequestRepository.save(refundReq);

        auditLogService.record(
                supportId, "SUPPORT", "REFUND_APPROVED",
                "REFUND_REQUEST", saved.getRefundRequestId(),
                payment.getTotalAmount(), "COMPLETED", "REFUNDED", reason);

        return toResponse(saved);
    }

    @Transactional
    public RefundRequestResponse rejectRefund(String refundRequestId, RefundDecisionRequest request) {
        RefundRequestEntity refundReq = refundRequestRepository.findById(refundRequestId)
                .orElseThrow(() -> new IllegalArgumentException("Refund request not found: " + refundRequestId));
        if (refundReq.getStatus() != RefundRequestStatus.PENDING) {
            throw new IllegalStateException("Refund request is already decided: " + refundReq.getStatus());
        }
        String supportId = (request.supportId() == null || request.supportId().isBlank())
                ? "SUPPORT" : request.supportId().trim();
        String reason = request.reason().trim();
        refundReq.reject(supportId, reason);
        RefundRequestEntity saved = refundRequestRepository.save(refundReq);

        auditLogService.record(
                supportId, "SUPPORT", "REFUND_REJECTED",
                "REFUND_REQUEST", saved.getRefundRequestId(),
                refundReq.getAmount(), "PENDING", "REJECTED", reason);
        return toResponse(saved);
    }

    private RefundRequestResponse toResponse(RefundRequestEntity e) {
        return new RefundRequestResponse(
                e.getRefundRequestId(),
                e.getPaymentId(),
                e.getPaymentReference(),
                e.getCustomerId(),
                e.getAmount(),
                e.getReason(),
                e.getStatus(),
                e.getApprovedBySupportId(),
                e.getDecisionReason(),
                e.getRequestedAt(),
                e.getDecidedAt());
    }
}
