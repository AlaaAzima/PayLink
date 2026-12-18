package com.example.paylink.AccountsAndWallet.service;

import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterCustomerRequest;
import com.example.paylink.AccountsAndWallet.dto.WalletSummaryResponse;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Public service contract for Customer account registration, verification upgrades, and lookups.
 */
public interface CustomerAccountService {

    CustomerResponse registerCustomer(RegisterCustomerRequest request);

    CustomerResponse getCustomerById(String customerId);

    CustomerResponse getCustomerByIdentifier(String identifier);

    CustomerResponse upgradeVerificationLevel(String customerId);

    CustomerResponse blockCustomer(String customerId, String reason, Instant blockedUntil, String actorId);

    CustomerResponse unblockCustomer(String customerId, String reason, String actorId);

    WalletSummaryResponse getCustomerWallet(String customerId);

    BigDecimal getCustomerDailyLimit(String customerId);

    boolean isCustomerBlocked(String customerId);
}
