package com.example.paylink.AccountsAndWallet.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.paylink.AccountsAndWallet.config.AccountLimitsProperties;
import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterCustomerRequest;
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
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class CustomerAccountServiceImplCoverageTest {

    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private VerificationLevelRepository verificationLevelRepository;

    private CustomerAccountServiceImpl service;
    private VerificationLevel basicLevel;

    @BeforeEach
    void setUp() {
        service = new CustomerAccountServiceImpl(
                customerRepository, verificationLevelRepository, new AccountLimitsProperties());
        basicLevel = new VerificationLevel(VerificationTier.BASIC, new BigDecimal("5000.00"));
    }

    @Test
    void shouldGetByIdentifierAndThrowForMissingOrMissingWallet() {
        Customer customer = Customer.register("01012345678", basicLevel, Instant.now());
        when(customerRepository.findByIdentifier("01012345678")).thenReturn(Optional.of(customer));
        when(customerRepository.findByIdentifier("")).thenReturn(Optional.empty());
        when(customerRepository.findById("cust-1")).thenReturn(Optional.of(customer));

        CustomerResponse response = service.getCustomerByIdentifier(" 01012345678 ");
        assertEquals("01012345678", response.identifier());
        assertThrows(AccountNotFoundException.class, () -> service.getCustomerByIdentifier(null));
        assertThrows(AccountNotFoundException.class, () -> service.getCustomerWallet("cust-1"));
    }

    @Test
    void shouldThrowWhenVerificationConfigMissing() {
        when(customerRepository.existsByIdentifier("01012345678")).thenReturn(false);
        when(verificationLevelRepository.findByTier(VerificationTier.BASIC))
                .thenReturn(Optional.empty());

        assertThrows(VerificationLevelNotFoundException.class,
                () -> service.registerCustomer(new RegisterCustomerRequest("01012345678")));
    }

    @Test
    void shouldTranslateUniqueConstraintRaceAndRethrowUnexpected() {
        when(customerRepository.existsByIdentifier("01012345678")).thenReturn(false, true);
        when(verificationLevelRepository.findByTier(VerificationTier.BASIC))
                .thenReturn(Optional.of(basicLevel));
        when(customerRepository.saveAndFlush(any(Customer.class)))
                .thenThrow(new DataIntegrityViolationException("dup"));
        assertThrows(DuplicateAccountException.class,
                () -> service.registerCustomer(new RegisterCustomerRequest("01012345678")));

        when(customerRepository.existsByIdentifier("01099999999")).thenReturn(false, false);
        when(verificationLevelRepository.findByTier(VerificationTier.BASIC))
                .thenReturn(Optional.of(basicLevel));
        when(customerRepository.saveAndFlush(any(Customer.class)))
                .thenThrow(new DataIntegrityViolationException("other"));
        assertThrows(DataIntegrityViolationException.class,
                () -> service.registerCustomer(new RegisterCustomerRequest("01099999999")));
    }

    @Test
    void shouldReturnWalletWhenPresent() {
        Customer customer = Customer.register("01012345678", basicLevel, Instant.now());
        customer.assignWallet(Wallet.create("EGP", Instant.now()));
        when(customerRepository.findById("cust-2")).thenReturn(Optional.of(customer));

        assertEquals("EGP", service.getCustomerWallet("cust-2").currency());
        verify(customerRepository).findById("cust-2");
    }
}
