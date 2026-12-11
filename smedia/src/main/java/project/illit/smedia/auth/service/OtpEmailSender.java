package project.illit.smedia.auth.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import project.illit.smedia.auth.config.OtpProperties;
import project.illit.smedia.auth.entity.OtpPurpose;
import project.illit.smedia.common.exception.BadRequestException;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

@Slf4j
@Service
@RequiredArgsConstructor
public class OtpEmailSender {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final OtpProperties otpProperties;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${spring.mail.password:}")
    private String mailPassword;

    public void sendOtpEmail(String toEmail, String otpCode, OtpPurpose purpose, int expirationSeconds) {
        JavaMailSender mailSender = mailSenderProvider != null ? mailSenderProvider.getIfAvailable() : null;
        boolean smtpConfigured = mailSender != null
                && mailUsername != null && !mailUsername.isBlank()
                && mailPassword != null && !mailPassword.isBlank();

        if (!smtpConfigured) {
            if (otpProperties.isLogFallbackWhenUnconfigured()) {
                log.warn("[DEV OTP FALLBACK] purpose={} email={} code={} expiresIn={}s",
                        purpose, toEmail, otpCode, expirationSeconds);
                return;
            }
            throw new BadRequestException("Email verification service is not configured");
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            helper.setFrom(mailUsername.trim(), otpProperties.getFromName());
            helper.setTo(toEmail);
            helper.setSubject(buildSubject(purpose));
            helper.setText(buildHtmlBody(otpCode, purpose, expirationSeconds), true);
            mailSender.send(message);
        } catch (MailException | MessagingException | UnsupportedEncodingException ex) {
            log.error("Failed to send OTP email for purpose={} to email={}: {}", purpose, toEmail, ex.getMessage());
            throw new BadRequestException("Unable to send verification email right now. Please try again later.");
        }
    }

    private String buildSubject(OtpPurpose purpose) {
        return switch (purpose) {
            case REGISTER -> "[IllitOne] Verify your email address";
            case FORGOT_PASSWORD -> "[IllitOne] Password reset verification code";
            case LOGIN_2FA -> "[IllitOne] Your sign-in verification code";
            case ENABLE_2FA -> "[IllitOne] Confirm enabling two-factor authentication";
            case DISABLE_2FA -> "[IllitOne] Confirm disabling two-factor authentication";
            case CHANGE_EMAIL -> "[IllitOne] Verify your new email address";
            case DEACTIVATE_ACCOUNT -> "[IllitOne] Confirm account deactivation";
        };
    }

    private String buildHtmlBody(String otpCode, OtpPurpose purpose, int expirationSeconds) {
        int validMinutes = Math.max(1, (int) Math.ceil(expirationSeconds / 60.0));
        String actionTitle = switch (purpose) {
            case REGISTER -> "Complete your IllitOne registration";
            case FORGOT_PASSWORD -> "Reset your IllitOne password";
            case LOGIN_2FA -> "Verify your IllitOne sign-in";
            case ENABLE_2FA -> "Enable email two-factor authentication";
            case DISABLE_2FA -> "Disable email two-factor authentication";
            case CHANGE_EMAIL -> "Confirm your new email address";
            case DEACTIVATE_ACCOUNT -> "Confirm account deactivation";
        };
        String actionDescription = switch (purpose) {
            case REGISTER -> "Enter the 6-digit verification code below to confirm your email and create your account.";
            case FORGOT_PASSWORD -> "Use the 6-digit verification code below to reset your account password.";
            case LOGIN_2FA -> "A sign-in attempt requires your 6-digit verification code to continue.";
            case ENABLE_2FA -> "Enter this 6-digit code in your Profile settings to enable email 2FA.";
            case DISABLE_2FA -> "Enter this 6-digit code in your Profile settings to disable email 2FA.";
            case CHANGE_EMAIL -> "Enter this 6-digit verification code in Settings to update your account email.";
            case DEACTIVATE_ACCOUNT -> "Enter this 6-digit verification code in Settings to confirm deactivating your account.";
        };

        return """
                <!DOCTYPE html>
                <html lang="en">
                <body style="margin:0;padding:0;background-color:#f4f6fa;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#111827;">
                  <div style="max-width:480px;margin:28px auto;padding:28px;background:#ffffff;border-radius:16px;border:1px solid #e5e7eb;">
                    <div style="font-size:20px;font-weight:800;letter-spacing:-0.02em;color:#111111;">IllitOne</div>
                    <h2 style="margin:14px 0 8px;font-size:18px;font-weight:700;color:#111827;">%s</h2>
                    <p style="margin:0 0 20px;font-size:14px;line-height:1.55;color:#4b5563;">%s</p>
                    <div style="margin:0 0 20px;padding:18px 16px;border-radius:12px;background:#f0fdff;border:1px solid #a5f3fc;text-align:center;">
                      <span style="display:inline-block;font-size:32px;font-weight:800;letter-spacing:8px;color:#0f172a;font-family:monospace;">%s</span>
                    </div>
                    <p style="margin:0 0 8px;font-size:13px;line-height:1.5;color:#4b5563;">
                      This code expires in <strong>%d minute(s)</strong> and can only be used once.
                    </p>
                    <p style="margin:0;font-size:12px;line-height:1.5;color:#6b7280;">
                      Never share this code with anyone. If you did not request it, you can safely ignore this email.
                    </p>
                  </div>
                </body>
                </html>
                """.formatted(actionTitle, actionDescription, otpCode, validMinutes);
    }
}
