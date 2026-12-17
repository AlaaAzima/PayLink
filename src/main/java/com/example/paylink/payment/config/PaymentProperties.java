package com.example.paylink.payment.config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration for Payment Processing (Student Brief 2.6).
 *
 * <p>{@code biller-timeout} is consumed by Biller Integration adapters. Payment uses it only to
 * document the contract: any live-biller call that does not answer within the timeout must be
 * reported back as {@code TIMEOUT}, which moves the payment to {@code UNKNOWN} (never FAILED).
 * UNKNOWN payments are re-queried up to {@code max-unknown-retries} times following
 * {@code retry-delays} (1, 5 and 15 minutes by default).
 */
@ConfigurationProperties(prefix = "paylink.payment")
public class PaymentProperties {

    private Duration billerTimeout = Duration.ofSeconds(10);
    private int maxUnknownRetries = 3;
    private List<Duration> retryDelays = new ArrayList<>(List.of(
            Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15)));
    private Duration retryPollDelay = Duration.ofSeconds(30);
    private boolean retrySchedulerEnabled = true;

    public Duration getBillerTimeout() {
        return billerTimeout;
    }

    public void setBillerTimeout(Duration billerTimeout) {
        this.billerTimeout = billerTimeout;
    }

    public int getMaxUnknownRetries() {
        return maxUnknownRetries;
    }

    public void setMaxUnknownRetries(int maxUnknownRetries) {
        this.maxUnknownRetries = maxUnknownRetries;
    }

    public List<Duration> getRetryDelays() {
        return retryDelays;
    }

    public void setRetryDelays(List<Duration> retryDelays) {
        this.retryDelays = retryDelays;
    }

    public Duration getRetryPollDelay() {
        return retryPollDelay;
    }

    public void setRetryPollDelay(Duration retryPollDelay) {
        this.retryPollDelay = retryPollDelay;
    }

    public boolean isRetrySchedulerEnabled() {
        return retrySchedulerEnabled;
    }

    public void setRetrySchedulerEnabled(boolean retrySchedulerEnabled) {
        this.retrySchedulerEnabled = retrySchedulerEnabled;
    }

    /**
     * Delay before the given 1-based UNKNOWN re-query attempt. Attempts beyond the configured
     * list reuse the last delay.
     */
    public Duration retryDelayForAttempt(int attempt) {
        if (retryDelays == null || retryDelays.isEmpty()) {
            return Duration.ofMinutes(1);
        }
        int index = Math.min(Math.max(attempt - 1, 0), retryDelays.size() - 1);
        Duration delay = retryDelays.get(index);
        return delay == null ? Duration.ofMinutes(1) : delay;
    }
}
