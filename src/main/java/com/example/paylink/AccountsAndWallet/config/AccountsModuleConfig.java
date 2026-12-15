package com.example.paylink.AccountsAndWallet.config;

import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Module configuration enabling AccountsAndWallet configuration properties.
 */
@Configuration
@EnableConfigurationProperties(AccountLimitsProperties.class)
public class AccountsModuleConfig {

    @Bean
    @ConditionalOnMissingBean
    public Clock payLinkClock() {
        return Clock.systemUTC();
    }
}
