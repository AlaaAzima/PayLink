package com.example.paylink.AccountsAndWallet.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.dto.WalletSummaryResponse;
import com.example.paylink.AccountsAndWallet.exception.AccountBlockedException;
import com.example.paylink.AccountsAndWallet.exception.AccountNotFoundException;
import com.example.paylink.AccountsAndWallet.exception.DuplicateAccountException;
import com.example.paylink.AccountsAndWallet.exception.InvalidVerificationUpgradeException;
import com.example.paylink.AccountsAndWallet.model.AccountStatus;
import com.example.paylink.AccountsAndWallet.model.VerificationTier;
import com.example.paylink.AccountsAndWallet.service.CustomerAccountService;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(CustomerAccountController.class)
class CustomerAccountControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CustomerAccountService customerAccountService;

    @Test
    void registerCustomerShouldReturn201Created() throws Exception {
        CustomerResponse response = new CustomerResponse(
                "cust-1",
                "01012345678",
                AccountStatus.ACTIVE,
                null,
                null,
                VerificationTier.BASIC,
                new BigDecimal("5000.00"),
                "wallet-1",
                "EGP",
                Instant.now());

        when(customerAccountService.registerCustomer(any())).thenReturn(response);

        mockMvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"01012345678\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value("cust-1"))
                .andExpect(jsonPath("$.verificationTier").value("BASIC"))
                .andExpect(jsonPath("$.dailyPaymentLimit").value(5000.00))
                .andExpect(jsonPath("$.walletCurrency").value("EGP"));
    }

    @Test
    void registerCustomerShouldReturn400WhenIdentifierBlank() throws Exception {
        mockMvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.identifier").exists());
    }

    @Test
    void registerCustomerShouldReturn409WhenDuplicate() throws Exception {
        when(customerAccountService.registerCustomer(any()))
                .thenThrow(new DuplicateAccountException("Duplicate identifier"));

        mockMvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"01012345678\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Duplicate identifier"));
    }

    @Test
    void upgradeVerificationShouldReturn200Ok() throws Exception {
        CustomerResponse upgraded = new CustomerResponse(
                "cust-1",
                "01012345678",
                AccountStatus.ACTIVE,
                null,
                null,
                VerificationTier.VERIFIED,
                new BigDecimal("30000.00"),
                "wallet-1",
                "EGP",
                Instant.now());

        when(customerAccountService.upgradeVerificationLevel("cust-1")).thenReturn(upgraded);

        mockMvc.perform(post("/api/customers/cust-1/verification-upgrade"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationTier").value("VERIFIED"))
                .andExpect(jsonPath("$.dailyPaymentLimit").value(30000.00));
    }

    @Test
    void upgradeVerificationShouldReturn409WhenAlreadyVerifiedOrBlocked() throws Exception {
        when(customerAccountService.upgradeVerificationLevel("cust-verified"))
                .thenThrow(new InvalidVerificationUpgradeException("Already VERIFIED"));
        when(customerAccountService.upgradeVerificationLevel("cust-blocked"))
                .thenThrow(new AccountBlockedException("Account is blocked"));

        mockMvc.perform(post("/api/customers/cust-verified/verification-upgrade"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/customers/cust-blocked/verification-upgrade"))
                .andExpect(status().isConflict());
    }

    @Test
    void getCustomerByIdShouldReturn404WhenNotFound() throws Exception {
        when(customerAccountService.getCustomerById("missing"))
                .thenThrow(new AccountNotFoundException("Customer not found"));

        mockMvc.perform(get("/api/customers/missing"))
                .andExpect(status().isNotFound());
    }

    @Test
    void getCustomerByIdentifierAndWalletShouldReturn200() throws Exception {
        CustomerResponse response = new CustomerResponse(
                "cust-1", "01012345678", AccountStatus.ACTIVE, null, null,
                VerificationTier.BASIC, new BigDecimal("5000.00"), "wallet-1", "EGP", Instant.now());
        when(customerAccountService.getCustomerByIdentifier("01012345678")).thenReturn(response);
        when(customerAccountService.getCustomerWallet("cust-1"))
                .thenReturn(new WalletSummaryResponse("wallet-1", "CUSTOMER", "cust-1", "EGP", Instant.now()));

        mockMvc.perform(get("/api/customers/by-identifier").param("identifier", "01012345678"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerId").value("cust-1"));
        mockMvc.perform(get("/api/customers/cust-1/wallet"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.walletId").value("wallet-1"))
                .andExpect(jsonPath("$.ownerType").value("CUSTOMER"));
    }
}
