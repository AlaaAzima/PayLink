package com.example.paylink.BillerIntegration.config;

import com.example.paylink.BillerIntegration.port.PaymentResultPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@EnableConfigurationProperties(BillerIntegrationProperties.class)
public class BillerIntegrationConfig {
    @Bean
    @ConditionalOnMissingBean(PaymentResultPort.class)
    PaymentResultPort pendingPaymentProcessingPort() {
        return new PaymentResultPort() {
            private final Logger logger = LoggerFactory.getLogger("PendingPaymentResultPort");
            @Override
            public void onBillerResult(String paymentReference,
                    com.example.paylink.BillerIntegration.dto.BillerOutcome outcome, String reason) {
                logger.error("Payment Processing has not registered PaymentResultPort. reference={}, outcome={}, reason={}",
                        paymentReference, outcome, reason);
                throw new IllegalStateException("Payment Processing must implement PaymentResultPort before callbacks can be finalized");
            }
        };
    }
}
