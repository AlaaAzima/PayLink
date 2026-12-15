package com.example.paylink.AccountsAndWallet.controller;

import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterCustomerRequest;
import com.example.paylink.AccountsAndWallet.dto.WalletSummaryResponse;
import com.example.paylink.AccountsAndWallet.service.CustomerAccountService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for Customer account registration, retrieval, and verification upgrades.
 */
@RestController
@RequestMapping("/api/customers")
public class CustomerAccountController {

    private final CustomerAccountService customerAccountService;

    public CustomerAccountController(CustomerAccountService customerAccountService) {
        this.customerAccountService = customerAccountService;
    }

    @PostMapping
    public ResponseEntity<CustomerResponse> registerCustomer(
            @Valid @RequestBody RegisterCustomerRequest request) {
        CustomerResponse response = customerAccountService.registerCustomer(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{customerId}")
    public ResponseEntity<CustomerResponse> getCustomerById(@PathVariable String customerId) {
        return ResponseEntity.ok(customerAccountService.getCustomerById(customerId));
    }

    @GetMapping("/by-identifier")
    public ResponseEntity<CustomerResponse> getCustomerByIdentifier(
            @RequestParam String identifier) {
        return ResponseEntity.ok(customerAccountService.getCustomerByIdentifier(identifier));
    }

    @PostMapping("/{customerId}/verification-upgrade")
    public ResponseEntity<CustomerResponse> upgradeVerificationLevel(
            @PathVariable String customerId) {
        return ResponseEntity.ok(customerAccountService.upgradeVerificationLevel(customerId));
    }

    @GetMapping("/{customerId}/wallet")
    public ResponseEntity<WalletSummaryResponse> getCustomerWallet(
            @PathVariable String customerId) {
        return ResponseEntity.ok(customerAccountService.getCustomerWallet(customerId));
    }
}
