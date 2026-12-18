package com.example.paylink.AccountsAndWallet.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Externalized configuration properties for the Accounts and Wallet module.
 */
@Validated
@ConfigurationProperties(prefix = "paylink.accounts")
public class AccountLimitsProperties {

    @NotBlank
    @Size(min = 3, max = 3)
    private String defaultCurrency = "EGP";

    @Valid
    @NotNull
    private Limits limits = new Limits();

    public String getDefaultCurrency() {
        return defaultCurrency;
    }

    public void setDefaultCurrency(String defaultCurrency) {
        this.defaultCurrency = defaultCurrency;
    }

    public Limits getLimits() {
        return limits;
    }

    public void setLimits(Limits limits) {
        this.limits = limits;
    }

    /**
     * Configurable daily payment limits per customer verification tier.
     */
    public static class Limits {

        @NotNull
        @DecimalMin(value = "0.01")
        private BigDecimal basicDailyLimit = new BigDecimal("5000.00");

        @NotNull
        @DecimalMin(value = "0.01")
        private BigDecimal verifiedDailyLimit = new BigDecimal("30000.00");

        public BigDecimal getBasicDailyLimit() {
            return basicDailyLimit;
        }

        public void setBasicDailyLimit(BigDecimal basicDailyLimit) {
            this.basicDailyLimit = basicDailyLimit;
        }

        public BigDecimal getVerifiedDailyLimit() {
            return verifiedDailyLimit;
        }

        public void setVerifiedDailyLimit(BigDecimal verifiedDailyLimit) {
            this.verifiedDailyLimit = verifiedDailyLimit;
        }
    }
}
