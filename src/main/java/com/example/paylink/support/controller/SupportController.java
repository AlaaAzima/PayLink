package com.example.paylink.support.controller;

import com.example.paylink.AccountsAndWallet.dto.AgentResponse;
import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.dto.LedgerEntryResponse;
import com.example.paylink.AccountsAndWallet.service.AgentAccountService;
import com.example.paylink.AccountsAndWallet.service.CustomerAccountService;
import com.example.paylink.AccountsAndWallet.service.WalletLedgerService;
import com.example.paylink.notification.dto.NotificationResponse;
import com.example.paylink.notification.service.NotificationService;
import com.example.paylink.payment.dto.response.PaymentResponse;
import com.example.paylink.payment.dto.response.PaymentTransitionResponse;
import com.example.paylink.payment.service.PaymentService;
import com.example.paylink.support.dto.BlockAccountRequest;
import com.example.paylink.support.dto.RefundDecisionRequest;
import com.example.paylink.support.dto.RefundRequestResponse;
import com.example.paylink.support.dto.SupportPaymentDetailsResponse;
import com.example.paylink.support.dto.UnblockAccountRequest;
import com.example.paylink.support.model.RefundRequestStatus;
import com.example.paylink.support.service.RefundService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Support Employee endpoints: payment reference lookup with full history (FR-20), manual account
 * block/unblock (FR-21), and refund request approvals (FR-27).
 */
@RestController
@RequestMapping("/api/support")
public class SupportController {

    private final PaymentService paymentService;
    private final WalletLedgerService walletLedgerService;
    private final NotificationService notificationService;
    private final CustomerAccountService customerAccountService;
    private final AgentAccountService agentAccountService;
    private final RefundService refundService;

    public SupportController(
            PaymentService paymentService,
            WalletLedgerService walletLedgerService,
            NotificationService notificationService,
            CustomerAccountService customerAccountService,
            AgentAccountService agentAccountService,
            RefundService refundService) {
        this.paymentService = paymentService;
        this.walletLedgerService = walletLedgerService;
        this.notificationService = notificationService;
        this.customerAccountService = customerAccountService;
        this.agentAccountService = agentAccountService;
        this.refundService = refundService;
    }

    @GetMapping("/payments/reference/{reference}")
    public SupportPaymentDetailsResponse searchPaymentByReference(@PathVariable String reference) {
        PaymentResponse payment = paymentService.getPaymentByReference(reference);
        List<PaymentTransitionResponse> transitions = paymentService.getPaymentHistory(payment.paymentId());
        List<LedgerEntryResponse> ledgerEntries = walletLedgerService.getEntriesByPaymentReference(payment.reference());
        List<NotificationResponse> notifications = notificationService.getNotificationsByPaymentId(payment.paymentId());
        return new SupportPaymentDetailsResponse(payment, transitions, ledgerEntries, notifications);
    }

    @PostMapping("/customers/{customerId}/block")
    public CustomerResponse blockCustomer(
            @PathVariable String customerId,
            @Valid @RequestBody BlockAccountRequest request) {
        return customerAccountService.blockCustomer(
                customerId, request.reason(), request.blockedUntil(), request.actorId());
    }

    @PostMapping("/customers/{customerId}/unblock")
    public CustomerResponse unblockCustomer(
            @PathVariable String customerId,
            @Valid @RequestBody UnblockAccountRequest request) {
        return customerAccountService.unblockCustomer(customerId, request.reason(), request.actorId());
    }

    @PostMapping("/agents/{agentId}/block")
    public AgentResponse blockAgent(
            @PathVariable String agentId,
            @Valid @RequestBody BlockAccountRequest request) {
        return agentAccountService.blockAgent(
                agentId, request.reason(), request.blockedUntil(), request.actorId());
    }

    @PostMapping("/agents/{agentId}/unblock")
    public AgentResponse unblockAgent(
            @PathVariable String agentId,
            @Valid @RequestBody UnblockAccountRequest request) {
        return agentAccountService.unblockAgent(agentId, request.reason(), request.actorId());
    }

    @GetMapping("/refund-requests")
    public List<RefundRequestResponse> listRefundRequests(
            @RequestParam(required = false) RefundRequestStatus status) {
        return refundService.listRefundRequests(status);
    }

    @PostMapping("/refund-requests/{refundRequestId}/approve")
    public RefundRequestResponse approveRefund(
            @PathVariable String refundRequestId,
            @Valid @RequestBody RefundDecisionRequest request) {
        return refundService.approveRefund(refundRequestId, request);
    }

    @PostMapping("/refund-requests/{refundRequestId}/reject")
    public RefundRequestResponse rejectRefund(
            @PathVariable String refundRequestId,
            @Valid @RequestBody RefundDecisionRequest request) {
        return refundService.rejectRefund(refundRequestId, request);
    }
}
