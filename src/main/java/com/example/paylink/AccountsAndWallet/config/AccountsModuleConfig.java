package com.example.paylink.AccountsAndWallet.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Module configuration enabling AccountsAndWallet configuration properties.
 */
@Configuration
@EnableConfigurationProperties(AccountLimitsProperties.class)
public class AccountsModuleConfig {
}
