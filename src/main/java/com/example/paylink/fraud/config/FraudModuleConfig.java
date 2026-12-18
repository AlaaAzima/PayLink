package com.example.paylink.fraud.config;

import com.example.paylink.fraud.chain.AmountLimitHandler;
import com.example.paylink.fraud.chain.BlockedAccountHandler;
import com.example.paylink.fraud.chain.DailyLimitHandler;
import com.example.paylink.fraud.chain.VelocityLimitHandler;
import com.example.paylink.fraud.provider.AccountLimitProvider;
import com.example.paylink.fraud.provider.AccountStatusProvider;
import com.example.paylink.fraud.provider.DailyPaymentProvider;
import com.example.paylink.fraud.provider.VelocityPaymentProvider;
import com.example.paylink.fraud.service.FraudCheckService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring configuration enabling Fraud Checks properties and wiring handler beans when their
 * provider collaborators are available.
 */
@Configuration
@EnableConfigurationProperties(FraudProperties.class)
public class FraudModuleConfig {

    @Bean
    @ConditionalOnMissingBean
    public AmountLimitHandler amountLimitHandler(FraudProperties fraudProperties) {
        return new AmountLimitHandler(fraudProperties);
    }

    @Bean
    @ConditionalOnBean(AccountStatusProvider.class)
    @ConditionalOnMissingBean
    public BlockedAccountHandler blockedAccountHandler(
            AccountStatusProvider accountStatusProvider) {
        return new BlockedAccountHandler(accountStatusProvider);
    }

    @Bean
    @ConditionalOnBean({DailyPaymentProvider.class, AccountLimitProvider.class})
    @ConditionalOnMissingBean
    public DailyLimitHandler dailyLimitHandler(
            DailyPaymentProvider dailyPaymentProvider,
            AccountLimitProvider accountLimitProvider) {
        return new DailyLimitHandler(dailyPaymentProvider, accountLimitProvider);
    }

    @Bean
    @ConditionalOnBean(VelocityPaymentProvider.class)
    @ConditionalOnMissingBean
    public VelocityLimitHandler velocityLimitHandler(
            VelocityPaymentProvider velocityPaymentProvider,
            FraudProperties fraudProperties) {
        return new VelocityLimitHandler(velocityPaymentProvider, fraudProperties);
    }

    @Bean
    @ConditionalOnBean({
        BlockedAccountHandler.class,
        AmountLimitHandler.class,
        DailyLimitHandler.class,
        VelocityLimitHandler.class
    })
    @ConditionalOnMissingBean
    public FraudCheckService fraudCheckService(
            BlockedAccountHandler blockedAccountHandler,
            AmountLimitHandler amountLimitHandler,
            DailyLimitHandler dailyLimitHandler,
            VelocityLimitHandler velocityLimitHandler) {
        return new FraudCheckService(
                blockedAccountHandler,
                amountLimitHandler,
                dailyLimitHandler,
                velocityLimitHandler);
    }
}
