package project.illit.smedia.payment.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.payment.stripe")
@Getter
@Setter
public class StripeProperties {

    private String secretKey = "";
    private String webhookSecret = "";
    private String apiBaseUrl = "https://api.stripe.com/v1";
    private String frontendBaseUrl = "http://localhost:3000";
    private long webhookToleranceSeconds = 300L;

    public boolean isSecretKeyConfigured() {
        return secretKey != null
                && !secretKey.isBlank()
                && !secretKey.startsWith("REPLACE_WITH_");
    }

    public boolean isWebhookSecretConfigured() {
        return webhookSecret != null
                && !webhookSecret.isBlank()
                && !webhookSecret.startsWith("REPLACE_WITH_");
    }

    public String normalizedFrontendBaseUrl() {
        String base = (frontendBaseUrl != null && !frontendBaseUrl.isBlank())
                ? frontendBaseUrl.trim()
                : "http://localhost:3000";
        return base.replaceAll("/+$", "");
    }

    public String normalizedApiBaseUrl() {
        String base = (apiBaseUrl != null && !apiBaseUrl.isBlank())
                ? apiBaseUrl.trim()
                : "https://api.stripe.com/v1";
        return base.replaceAll("/+$", "");
    }
}
