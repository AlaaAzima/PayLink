package com.example.paylink.AccountsAndWallet.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.paylink.AccountsAndWallet.config.AccountLimitsProperties;
import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterCustomerRequest;
import com.example.paylink.AccountsAndWallet.dto.WalletSummaryResponse;
import com.example.paylink.AccountsAndWallet.exception.AccountBlockedException;
import com.example.paylink.AccountsAndWallet.exception.AccountNotFoundException;
import com.example.paylink.AccountsAndWallet.exception.DuplicateAccountException;
import com.example.paylink.AccountsAndWallet.exception.InvalidVerificationUpgradeException;
import com.example.paylink.AccountsAndWallet.model.AccountStatus;
import com.example.paylink.AccountsAndWallet.model.Customer;
import com.example.paylink.AccountsAndWallet.model.VerificationLevel;
import com.example.paylink.AccountsAndWallet.model.VerificationTier;
import com.example.paylink.AccountsAndWallet.model.Wallet;
import com.example.paylink.AccountsAndWallet.repository.CustomerRepository;
import com.example.paylink.AccountsAndWallet.repository.VerificationLevelRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CustomerAccountServiceImplTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private VerificationLevelRepository verificationLevelRepository;

    private AccountLimitsProperties properties;
    private CustomerAccountServiceImpl service;
    private VerificationLevel basicLevel;
    private VerificationLevel verifiedLevel;

    @BeforeEach
    void setUp() {
        properties = new AccountLimitsProperties();
        service = new CustomerAccountServiceImpl(
                customerRepository, verificationLevelRepository, properties);
        basicLevel = new VerificationLevel(VerificationTier.BASIC, new BigDecimal("5000.00"));
        verifiedLevel =
                new VerificationLevel(VerificationTier.VERIFIED, new BigDecimal("30000.00"));
    }

    @Test
    void registerCustomerShouldCreateActiveBasicCustomerWithEgpWallet() {
        when(customerRepository.existsByIdentifier("01012345678")).thenReturn(false);
        when(verificationLevelRepository.findByTier(VerificationTier.BASIC))
                .thenReturn(Optional.of(basicLevel));
        when(customerRepository.saveAndFlush(any(Customer.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CustomerResponse response =
                service.registerCustomer(new RegisterCustomerRequest("  01012345678  "));

        assertNotNull(response.customerId());
        assertEquals("01012345678", response.identifier());
        assertEquals(AccountStatus.ACTIVE, response.accountStatus());
        assertEquals(VerificationTier.BASIC, response.verificationTier());
        assertEquals(new BigDecimal("5000.00"), response.dailyPaymentLimit());
        assertNotNull(response.walletId());
        assertEquals("EGP", response.walletCurrency());
    }

    @Test
    void registerCustomerShouldRejectDuplicateIdentifier() {
        when(customerRepository.existsByIdentifier("01012345678")).thenReturn(true);

        assertThrows(
                DuplicateAccountException.class,
                () -> service.registerCustomer(new RegisterCustomerRequest("01012345678")));

        verify(customerRepository, never()).saveAndFlush(any());
    }

    @Test
    void upgradeVerificationLevelShouldUpgradeBasicCustomerToVerified() {
        Customer customer = Customer.register("01012345678", basicLevel, Instant.now());
        customer.assignWallet(Wallet.create("EGP", Instant.now()));

        when(customerRepository.findById(customer.getCustomerId()))
                .thenReturn(Optional.of(customer));
        when(verificationLevelRepository.findByTier(VerificationTier.VERIFIED))
                .thenReturn(Optional.of(verifiedLevel));
        when(customerRepository.save(any(Customer.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CustomerResponse response = service.upgradeVerificationLevel(customer.getCustomerId());

        assertEquals(VerificationTier.VERIFIED, response.verificationTier());
        assertEquals(new BigDecimal("30000.00"), response.dailyPaymentLimit());
    }

    @Test
    void upgradeVerificationLevelShouldRejectAlreadyVerifiedCustomer() {
        Customer customer = Customer.register("01012345678", verifiedLevel, Instant.now());
        when(customerRepository.findById(customer.getCustomerId()))
                .thenReturn(Optional.of(customer));
        when(verificationLevelRepository.findByTier(VerificationTier.VERIFIED))
                .thenReturn(Optional.of(verifiedLevel));

        assertThrows(
                InvalidVerificationUpgradeException.class,
                () -> service.upgradeVerificationLevel(customer.getCustomerId()));
        verify(customerRepository, never()).save(any());
    }

    @Test
    void upgradeVerificationLevelShouldRejectBlockedCustomer() {
        Customer customer = Customer.register("01012345678", basicLevel, Instant.now());
        customer.block("Suspicious activity", null);
        when(customerRepository.findById(customer.getCustomerId()))
                .thenReturn(Optional.of(customer));
        when(verificationLevelRepository.findByTier(VerificationTier.VERIFIED))
                .thenReturn(Optional.of(verifiedLevel));

        assertThrows(
                AccountBlockedException.class,
                () -> service.upgradeVerificationLevel(customer.getCustomerId()));
        verify(customerRepository, never()).save(any());
    }

    @Test
    void getCustomerWalletAndHelpersShouldReturnExpectedData() {
        Customer customer = Customer.register("01012345678", basicLevel, Instant.now());
        Wallet wallet = Wallet.create("EGP", Instant.now());
        customer.assignWallet(wallet);

        when(customerRepository.findById(customer.getCustomerId()))
                .thenReturn(Optional.of(customer));

        WalletSummaryResponse walletSummary = service.getCustomerWallet(customer.getCustomerId());
        assertEquals(wallet.getWalletId(), walletSummary.walletId());
        assertEquals("CUSTOMER", walletSummary.ownerType());
        assertEquals("EGP", walletSummary.currency());
        assertEquals(new BigDecimal("5000.00"),
                service.getCustomerDailyLimit(customer.getCustomerId()));
        assertFalse(service.isCustomerBlocked(customer.getCustomerId()));
    }

    @Test
    void getCustomerByIdShouldThrowWhenMissing() {
        when(customerRepository.findById("missing-id")).thenReturn(Optional.empty());

        assertThrows(
                AccountNotFoundException.class,
                () -> service.getCustomerById("missing-id"));
    }
}
