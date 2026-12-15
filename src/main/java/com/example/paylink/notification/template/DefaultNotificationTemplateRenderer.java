package com.example.paylink.notification.template;

import com.example.paylink.notification.config.NotificationProperties;
import com.example.paylink.notification.event.PaymentOutcomeEvent;
import com.example.paylink.notification.model.NotificationChannel;
import com.example.paylink.notification.model.NotificationOutcomeType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Renders reusable, externalized notification templates from {@link NotificationProperties} while
 * safely defaulting missing variables.
 */
@Component
public class DefaultNotificationTemplateRenderer implements NotificationTemplateRenderer {

    private static final String DEFAULT_VALUE = "N/A";
    private static final String DEFAULT_FAILURE_REASON = "Payment could not be completed";

    private final NotificationProperties properties;

    public DefaultNotificationTemplateRenderer(NotificationProperties properties) {
        this.properties = Objects.requireNonNull(
                properties, "NotificationProperties must not be null");
    }

    @Override
    public NotificationMessage render(PaymentOutcomeEvent event, NotificationChannel channel) {
        Objects.requireNonNull(event, "PaymentOutcomeEvent must not be null");
        Objects.requireNonNull(channel, "NotificationChannel must not be null");

        NotificationProperties.Templates templates = properties.getTemplates();
        boolean completed = event.outcome() == NotificationOutcomeType.PAYMENT_COMPLETED;
        String outcomeKey = completed ? "completed" : "failed";
        String templateKey = "payment-" + outcomeKey + "-" + channel.name().toLowerCase(Locale.ROOT);

        Map<String, String> variables = buildVariables(event);

        String subjectTemplate;
        String bodyTemplate;
        switch (channel) {
            case SMS -> {
                subjectTemplate = null;
                bodyTemplate = completed ? templates.getSmsCompleted() : templates.getSmsFailed();
            }
            case PUSH -> {
                subjectTemplate = completed
                        ? templates.getPushCompletedTitle()
                        : templates.getPushFailedTitle();
                bodyTemplate = completed
                        ? templates.getPushCompletedBody()
                        : templates.getPushFailedBody();
            }
            case EMAIL -> {
                subjectTemplate = completed
                        ? templates.getEmailCompletedSubject()
                        : templates.getEmailFailedSubject();
                bodyTemplate = completed
                        ? templates.getEmailCompletedBody()
                        : templates.getEmailFailedBody();
            }
            default -> throw new IllegalArgumentException(
                    "Unsupported notification channel: " + channel);
        }

        String subject = applyVariables(subjectTemplate, variables);
        String body = applyVariables(bodyTemplate, variables);
        return new NotificationMessage(templateKey, subject, body);
    }

    private Map<String, String> buildVariables(PaymentOutcomeEvent event) {
        return Map.of(
                "{paymentReference}", valueOrDefault(event.paymentReference(), DEFAULT_VALUE),
                "{billerName}", valueOrDefault(event.billerName(), DEFAULT_VALUE),
                "{totalAmount}", formatAmount(event.totalAmount()),
                "{currency}", valueOrDefault(event.currency(), "EGP").toUpperCase(Locale.ROOT),
                "{failureReason}", valueOrDefault(event.failureReason(), DEFAULT_FAILURE_REASON)
        );
    }

    private String applyVariables(String template, Map<String, String> variables) {
        if (template == null) {
            return null;
        }
        String result = template;
        for (Map.Entry<String, String> entry : variables.entrySet()) {
            result = result.replace(entry.getKey(), entry.getValue());
        }
        return result;
    }

    private String formatAmount(BigDecimal amount) {
        if (amount == null) {
            return DEFAULT_VALUE;
        }
        return amount.setScale(2, RoundingMode.HALF_EVEN).toPlainString();
    }

    private String valueOrDefault(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value.trim();
    }
}
