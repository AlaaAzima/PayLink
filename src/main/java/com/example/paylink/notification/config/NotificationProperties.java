package com.example.paylink.notification.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Externalized configuration properties for the Notifications module (channels, templates, retry
 * policy, and provider mode).
 */
@Validated
@ConfigurationProperties(prefix = "paylink.notifications")
public class NotificationProperties {

    @Valid
    @NotNull
    private Retry retry = new Retry();

    @Valid
    @NotNull
    private Channels channels = new Channels();

    @Valid
    @NotNull
    private Providers providers = new Providers();

    @Valid
    @NotNull
    private Templates templates = new Templates();

    public Retry getRetry() {
        return retry;
    }

    public void setRetry(Retry retry) {
        this.retry = retry;
    }

    public Channels getChannels() {
        return channels;
    }

    public void setChannels(Channels channels) {
        this.channels = channels;
    }

    public Providers getProviders() {
        return providers;
    }

    public void setProviders(Providers providers) {
        this.providers = providers;
    }

    public Templates getTemplates() {
        return templates;
    }

    public void setTemplates(Templates templates) {
        this.templates = templates;
    }

    @AssertTrue(message = "Notification retry delays must be positive")
    public boolean isRetryDurationsValid() {
        if (retry == null
                || retry.getRetryDelay() == null
                || retry.getRetryPollDelay() == null) {
            return true;
        }
        return !retry.getRetryDelay().isNegative()
                && !retry.getRetryDelay().isZero()
                && !retry.getRetryPollDelay().isNegative()
                && !retry.getRetryPollDelay().isZero();
    }

    /**
     * Retry policy configuration: 1 initial attempt plus up to {@code maxRetries} (3 by default),
     * totaling 4 delivery attempts before marking a notification {@code UNDELIVERED}.
     */
    public static class Retry {

        @Min(0)
        private int maxRetries = 3;

        @NotNull
        private Duration retryDelay = Duration.ofSeconds(30);

        private boolean schedulerEnabled = true;

        @NotNull
        private Duration retryPollDelay = Duration.ofSeconds(30);

        public int getMaxRetries() {
            return maxRetries;
        }

        public void setMaxRetries(int maxRetries) {
            this.maxRetries = maxRetries;
        }

        public Duration getRetryDelay() {
            return retryDelay;
        }

        public void setRetryDelay(Duration retryDelay) {
            this.retryDelay = retryDelay;
        }

        public boolean isSchedulerEnabled() {
            return schedulerEnabled;
        }

        public void setSchedulerEnabled(boolean schedulerEnabled) {
            this.schedulerEnabled = schedulerEnabled;
        }

        public Duration getRetryPollDelay() {
            return retryPollDelay;
        }

        public void setRetryPollDelay(Duration retryPollDelay) {
            this.retryPollDelay = retryPollDelay;
        }
    }

    /**
     * Per-channel enablement toggles. FR-22 enables SMS and PUSH by default; EMAIL remains
     * disabled unless explicitly turned on.
     */
    public static class Channels {

        private boolean smsEnabled = true;
        private boolean pushEnabled = true;
        private boolean emailEnabled = false;

        public boolean isSmsEnabled() {
            return smsEnabled;
        }

        public void setSmsEnabled(boolean smsEnabled) {
            this.smsEnabled = smsEnabled;
        }

        public boolean isPushEnabled() {
            return pushEnabled;
        }

        public void setPushEnabled(boolean pushEnabled) {
            this.pushEnabled = pushEnabled;
        }

        public boolean isEmailEnabled() {
            return emailEnabled;
        }

        public void setEmailEnabled(boolean emailEnabled) {
            this.emailEnabled = emailEnabled;
        }
    }

    /**
     * External/mock provider selection and non-secret metadata.
     */
    public static class Providers {

        @NotBlank
        private String mode = "mock";

        @NotBlank
        private String smsSenderId = "PayLink";

        @NotBlank
        private String pushAppId = "paylink-mobile";

        @NotBlank
        private String emailFromAddress = "no-reply@paylink.local";

        public String getMode() {
            return mode;
        }

        public void setMode(String mode) {
            this.mode = mode;
        }

        public String getSmsSenderId() {
            return smsSenderId;
        }

        public void setSmsSenderId(String smsSenderId) {
            this.smsSenderId = smsSenderId;
        }

        public String getPushAppId() {
            return pushAppId;
        }

        public void setPushAppId(String pushAppId) {
            this.pushAppId = pushAppId;
        }

        public String getEmailFromAddress() {
            return emailFromAddress;
        }

        public void setEmailFromAddress(String emailFromAddress) {
            this.emailFromAddress = emailFromAddress;
        }
    }

    /**
     * Reusable message templates with safe local defaults.
     */
    public static class Templates {

        @NotBlank
        private String smsCompleted =
                "PayLink: Payment {paymentReference} for {billerName} ({totalAmount} {currency}) "
                        + "completed.";

        @NotBlank
        private String smsFailed =
                "PayLink: Payment {paymentReference} for {billerName} ({totalAmount} {currency}) "
                        + "failed. Reason: {failureReason}.";

        @NotBlank
        private String pushCompletedTitle = "Payment Successful";

        @NotBlank
        private String pushCompletedBody =
                "Your {billerName} payment {paymentReference} of {totalAmount} {currency} was "
                        + "completed.";

        @NotBlank
        private String pushFailedTitle = "Payment Failed";

        @NotBlank
        private String pushFailedBody =
                "Your {billerName} payment {paymentReference} of {totalAmount} {currency} failed: "
                        + "{failureReason}.";

        @NotBlank
        private String emailCompletedSubject = "PayLink Receipt - Payment {paymentReference}";

        @NotBlank
        private String emailCompletedBody =
                "Hello, your payment {paymentReference} to {billerName} for "
                        + "{totalAmount} {currency} has completed successfully.";

        @NotBlank
        private String emailFailedSubject = "PayLink Alert - Payment {paymentReference} Failed";

        @NotBlank
        private String emailFailedBody =
                "Hello, your payment {paymentReference} to {billerName} for "
                        + "{totalAmount} {currency} failed. Reason: {failureReason}.";

        public String getSmsCompleted() {
            return smsCompleted;
        }

        public void setSmsCompleted(String smsCompleted) {
            this.smsCompleted = smsCompleted;
        }

        public String getSmsFailed() {
            return smsFailed;
        }

        public void setSmsFailed(String smsFailed) {
            this.smsFailed = smsFailed;
        }

        public String getPushCompletedTitle() {
            return pushCompletedTitle;
        }

        public void setPushCompletedTitle(String pushCompletedTitle) {
            this.pushCompletedTitle = pushCompletedTitle;
        }

        public String getPushCompletedBody() {
            return pushCompletedBody;
        }

        public void setPushCompletedBody(String pushCompletedBody) {
            this.pushCompletedBody = pushCompletedBody;
        }

        public String getPushFailedTitle() {
            return pushFailedTitle;
        }

        public void setPushFailedTitle(String pushFailedTitle) {
            this.pushFailedTitle = pushFailedTitle;
        }

        public String getPushFailedBody() {
            return pushFailedBody;
        }

        public void setPushFailedBody(String pushFailedBody) {
            this.pushFailedBody = pushFailedBody;
        }

        public String getEmailCompletedSubject() {
            return emailCompletedSubject;
        }

        public void setEmailCompletedSubject(String emailCompletedSubject) {
            this.emailCompletedSubject = emailCompletedSubject;
        }

        public String getEmailCompletedBody() {
            return emailCompletedBody;
        }

        public void setEmailCompletedBody(String emailCompletedBody) {
            this.emailCompletedBody = emailCompletedBody;
        }

        public String getEmailFailedSubject() {
            return emailFailedSubject;
        }

        public void setEmailFailedSubject(String emailFailedSubject) {
            this.emailFailedSubject = emailFailedSubject;
        }

        public String getEmailFailedBody() {
            return emailFailedBody;
        }

        public void setEmailFailedBody(String emailFailedBody) {
            this.emailFailedBody = emailFailedBody;
        }
    }
}
