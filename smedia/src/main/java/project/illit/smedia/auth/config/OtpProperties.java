package project.illit.smedia.auth.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.otp")
public class OtpProperties {

    private int expirationSeconds = 300;
    private int resendCooldownSeconds = 60;
    private int maxAttempts = 5;
    private String fromName = "IllitOne";
    private boolean logFallbackWhenUnconfigured = true;
}
