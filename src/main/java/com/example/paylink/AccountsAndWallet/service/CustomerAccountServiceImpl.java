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
import java.math.BigDecimal;
import java.time.Instant;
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

    public CustomerAccountServiceImpl(
            CustomerRepository customerRepository,
            VerificationLevelRepository verificationLevelRepository,
            AccountLimitsProperties properties) {
        this.customerRepository = customerRepository;
        this.verificationLevelRepository = verificationLevelRepository;
        this.properties = properties;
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
        customer.upgradeTo(verifiedLevel);
        Customer saved = customerRepository.save(customer);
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
