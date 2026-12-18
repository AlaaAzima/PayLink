package com.example.paylink.AccountsAndWallet.service;

import com.example.paylink.AccountsAndWallet.config.AccountLimitsProperties;
import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterCustomerRequest;
import com.example.paylink.AccountsAndWallet.dto.WalletSummaryResponse;
import com.example.paylink.AccountsAndWallet.exception.AccountNotFoundException;
import com.example.paylink.AccountsAndWallet.exception.DuplicateAccountException;
import com.example.paylink.AccountsAndWallet.exception.VerificationLevelNotFoundException;
import com.example.paylink.AccountsAndWallet.model.Customer;
import com.example.paylink.AccountsAndWallet.model.VerificationLevel;
import com.example.paylink.AccountsAndWallet.model.VerificationTier;
import com.example.paylink.AccountsAndWallet.model.Wallet;
import com.example.paylink.AccountsAndWallet.repository.CustomerRepository;
import com.example.paylink.AccountsAndWallet.repository.VerificationLevelRepository;
import com.example.paylink.audit.service.AuditLogService;
import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default implementation of {@link CustomerAccountService}.
 */
@Service
public class CustomerAccountServiceImpl implements CustomerAccountService {

    private final CustomerRepository customerRepository;
    private final VerificationLevelRepository verificationLevelRepository;
    private final AccountLimitsProperties properties;
    private final AuditLogService auditLogService;

    public CustomerAccountServiceImpl(
            CustomerRepository customerRepository,
            VerificationLevelRepository verificationLevelRepository,
            AccountLimitsProperties properties) {
        this(customerRepository, verificationLevelRepository, properties, null);
    }

    @Autowired
    public CustomerAccountServiceImpl(
            CustomerRepository customerRepository,
            VerificationLevelRepository verificationLevelRepository,
            AccountLimitsProperties properties,
            AuditLogService auditLogService) {
        this.customerRepository = customerRepository;
        this.verificationLevelRepository = verificationLevelRepository;
        this.properties = properties;
        this.auditLogService = auditLogService;
    }

    @Override
    @Transactional
    public CustomerResponse registerCustomer(RegisterCustomerRequest request) {
        String normalizedIdentifier = request.identifier().trim();
        if (customerRepository.existsByIdentifier(normalizedIdentifier)) {
            throw new DuplicateAccountException(
                    "A customer account already exists for identifier: " + normalizedIdentifier);
        }

        VerificationLevel basicLevel = findVerificationLevelOrThrow(VerificationTier.BASIC);
        Instant now = Instant.now();

        Customer customer = Customer.register(normalizedIdentifier, basicLevel, now);
        Wallet wallet = Wallet.create(properties.getDefaultCurrency(), now);
        customer.assignWallet(wallet);

        try {
            Customer saved = customerRepository.saveAndFlush(customer);
            return mapToResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            if (customerRepository.existsByIdentifier(normalizedIdentifier)) {
                throw new DuplicateAccountException(
                        "A customer account already exists for identifier: "
                                + normalizedIdentifier);
            }
            throw ex;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerResponse getCustomerById(String customerId) {
        return mapToResponse(findCustomerOrThrow(customerId));
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerResponse getCustomerByIdentifier(String identifier) {
        String normalizedIdentifier = identifier == null ? "" : identifier.trim();
        Customer customer = customerRepository.findByIdentifier(normalizedIdentifier)
                .orElseThrow(() -> new AccountNotFoundException(
                        "Customer not found with identifier: " + normalizedIdentifier));
        return mapToResponse(customer);
    }

    @Override
    @Transactional
    public CustomerResponse upgradeVerificationLevel(String customerId) {
        Customer customer = findCustomerOrThrow(customerId);
        VerificationLevel verifiedLevel = findVerificationLevelOrThrow(VerificationTier.VERIFIED);
        String prevTier = customer.getVerificationTier().name();
        customer.upgradeTo(verifiedLevel);
        Customer saved = customerRepository.save(customer);
        if (auditLogService != null) {
            auditLogService.record(
                    customerId, "CUSTOMER", "CUSTOMER_VERIFICATION_UPGRADED",
                    "CUSTOMER", customer.getCustomerId(), null, prevTier, "VERIFIED",
                    "Customer upgraded verification tier from " + prevTier + " to VERIFIED");
        }
        return mapToResponse(saved);
    }

    @Override
    @Transactional
    public CustomerResponse blockCustomer(
            String customerId, String reason, Instant blockedUntil, String actorId) {
        Customer customer = findCustomerOrThrow(customerId);
        String prevStatus = customer.getAccountStatus().name();
        customer.block(reason, blockedUntil);
        Customer saved = customerRepository.save(customer);
        if (auditLogService != null) {
            String actor = (actorId == null || actorId.isBlank()) ? "SUPPORT" : actorId.trim();
            auditLogService.record(
                    actor, "SUPPORT", "ACCOUNT_BLOCKED",
                    "CUSTOMER", customer.getCustomerId(), null, prevStatus, "BLOCKED", reason);
        }
        return mapToResponse(saved);
    }

    @Override
    @Transactional
    public CustomerResponse unblockCustomer(String customerId, String reason, String actorId) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Unblock reason must not be blank");
        }
        Customer customer = findCustomerOrThrow(customerId);
        String prevStatus = customer.getAccountStatus().name();
        customer.unblock();
        Customer saved = customerRepository.save(customer);
        if (auditLogService != null) {
            String actor = (actorId == null || actorId.isBlank()) ? "SUPPORT" : actorId.trim();
            auditLogService.record(
                    actor, "SUPPORT", "ACCOUNT_UNBLOCKED",
                    "CUSTOMER", customer.getCustomerId(), null, prevStatus, "ACTIVE", reason);
        }
        return mapToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public WalletSummaryResponse getCustomerWallet(String customerId) {
        Customer customer = findCustomerOrThrow(customerId);
        Wallet wallet = customer.getWallet();
        if (wallet == null) {
            throw new AccountNotFoundException(
                    "Wallet not found for customer: " + customerId);
        }
        return new WalletSummaryResponse(
                wallet.getWalletId(),
                "CUSTOMER",
                customer.getCustomerId(),
                wallet.getCurrency(),
                wallet.getCreatedAt()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal getCustomerDailyLimit(String customerId) {
        return findCustomerOrThrow(customerId).getDailyPaymentLimit();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isCustomerBlocked(String customerId) {
        return findCustomerOrThrow(customerId).isBlocked();
    }

    private Customer findCustomerOrThrow(String customerId) {
        return customerRepository.findById(customerId)
                .orElseThrow(() -> new AccountNotFoundException(
                        "Customer not found with id: " + customerId));
    }

    private VerificationLevel findVerificationLevelOrThrow(VerificationTier tier) {
        return verificationLevelRepository.findByTier(tier)
                .orElseThrow(() -> new VerificationLevelNotFoundException(
                        "Verification level configuration not found for tier: " + tier));
    }

    private CustomerResponse mapToResponse(Customer customer) {
        Wallet wallet = customer.getWallet();
        return new CustomerResponse(
                customer.getCustomerId(),
                customer.getIdentifier(),
                customer.getAccountStatus(),
                customer.getBlockedUntil(),
                customer.getBlockReason(),
                customer.getVerificationTier(),
                customer.getDailyPaymentLimit(),
                wallet != null ? wallet.getWalletId() : null,
                wallet != null ? wallet.getCurrency() : null,
                customer.getCreatedAt()
        );
    }
}
