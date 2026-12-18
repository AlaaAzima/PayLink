package com.example.paylink.payment.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Enables Payment Processing configuration properties. Scheduling is already enabled by the
 * Notifications module configuration, so the UNKNOWN retry scheduler in this module runs too.
 */
@Configuration
@EnableConfigurationProperties(PaymentProperties.class)
public class PaymentModuleConfig {
}
