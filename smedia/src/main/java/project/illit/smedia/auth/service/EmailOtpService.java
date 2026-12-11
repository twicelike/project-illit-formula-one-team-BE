package project.illit.smedia.auth.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import project.illit.smedia.auth.config.OtpProperties;
import project.illit.smedia.auth.dto.OtpChallengeResponse;
import project.illit.smedia.auth.entity.EmailOtp;
import project.illit.smedia.auth.entity.OtpPurpose;
import project.illit.smedia.auth.repository.EmailOtpRepository;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.TooManyRequestsException;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;

@Service
@RequiredArgsConstructor
public class EmailOtpService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final EmailOtpRepository emailOtpRepository;
    private final PasswordEncoder passwordEncoder;
    private final OtpEmailSender otpEmailSender;
    private final OtpProperties otpProperties;
    private final ObjectProvider<PlatformTransactionManager> transactionManagerProvider;

    public OtpChallengeResponse issueOtp(String rawEmail, OtpPurpose purpose, boolean withChallengeToken) {
        String email = normalizeEmail(rawEmail);
        LocalDateTime now = LocalDateTime.now();

        int cooldownSeconds = Math.max(1, otpProperties.getResendCooldownSeconds());
        emailOtpRepository.findFirstByEmailIgnoreCaseAndPurposeOrderByCreatedAtDesc(email, purpose)
                .ifPresent(latest -> {
                    if (latest.getCreatedAt() != null) {
                        long elapsed = Math.max(0L, Duration.between(latest.getCreatedAt(), now).getSeconds());
                        if (elapsed < cooldownSeconds) {
                            long waitSeconds = cooldownSeconds - elapsed;
                            throw new TooManyRequestsException(
                                    "Please wait " + waitSeconds + " seconds before requesting a new code",
                                    waitSeconds
                            );
                        }
                    }
                });

        List<EmailOtp> activeOtps = emailOtpRepository.findAllByEmailIgnoreCaseAndPurposeAndConsumedAtIsNull(email, purpose);
        if (!activeOtps.isEmpty()) {
            for (EmailOtp active : activeOtps) {
                active.setConsumedAt(now);
            }
            emailOtpRepository.saveAll(activeOtps);
        }

        String code = generateNumericCode();
        String challengeToken = withChallengeToken ? generateChallengeToken() : null;
        int expirationSeconds = Math.max(60, otpProperties.getExpirationSeconds());
        int maxAttempts = Math.max(1, otpProperties.getMaxAttempts());

        EmailOtp otp = EmailOtp.builder()
                .email(email)
                .purpose(purpose)
                .codeHash(passwordEncoder.encode(code))
                .challengeToken(challengeToken)
                .attempts(0)
                .maxAttempts(maxAttempts)
                .expiresAt(now.plusSeconds(expirationSeconds))
                .createdAt(now)
                .build();
        emailOtpRepository.save(otp);

        otpEmailSender.sendOtpEmail(email, code, purpose, expirationSeconds);

        return OtpChallengeResponse.builder()
                .email(email)
                .maskedEmail(maskEmail(email))
                .purpose(purpose.name())
                .expiresInSeconds(expirationSeconds)
                .resendAfterSeconds(cooldownSeconds)
                .challengeToken(challengeToken)
                .build();
    }

    public void verifyAndConsume(String rawEmail, OtpPurpose purpose, String rawCode) {
        String email = normalizeEmail(rawEmail);
        EmailOtp otp = emailOtpRepository
                .findFirstByEmailIgnoreCaseAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(email, purpose)
                .orElseThrow(() -> new BadRequestException("Verification code is invalid or expired. Please request a new code."));
        verifyAndConsumeEntity(otp, rawCode);
    }

    public String verifyAndConsumeChallenge(String challengeToken, OtpPurpose purpose, String rawCode) {
        String token = challengeToken != null ? challengeToken.trim() : "";
        if (token.isBlank()) {
            throw new BadRequestException("Login verification session is invalid or expired. Please sign in again.");
        }
        EmailOtp otp = emailOtpRepository
                .findByChallengeTokenAndPurposeAndConsumedAtIsNull(token, purpose)
                .orElseThrow(() -> new BadRequestException("Login verification session is invalid or expired. Please sign in again."));
        verifyAndConsumeEntity(otp, rawCode);
        return otp.getEmail();
    }

    public OtpChallengeResponse resendChallenge(String challengeToken, OtpPurpose purpose) {
        String token = challengeToken != null ? challengeToken.trim() : "";
        if (token.isBlank()) {
            throw new BadRequestException("Login verification session expired. Please sign in again.");
        }
        EmailOtp existing = emailOtpRepository
                .findByChallengeTokenAndPurposeAndConsumedAtIsNull(token, purpose)
                .orElseThrow(() -> new BadRequestException("Login verification session expired. Please sign in again."));

        int attempts = existing.getAttempts() != null ? existing.getAttempts() : 0;
        int maxAttempts = existing.getMaxAttempts() != null ? existing.getMaxAttempts() : otpProperties.getMaxAttempts();
        if (attempts >= maxAttempts) {
            throw new BadRequestException("Login verification session expired. Please sign in again.");
        }

        return issueOtp(existing.getEmail(), purpose, true);
    }

    public static String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return "";
        }
        int atIndex = email.indexOf('@');
        if (atIndex <= 0) {
            return "***";
        }
        String local = email.substring(0, atIndex);
        String domain = email.substring(atIndex);
        if (local.length() == 1) {
            return "*" + domain;
        }
        if (local.length() == 2) {
            return local.charAt(0) + "*" + domain;
        }
        return local.substring(0, 2) + "***" + domain;
    }

    public OtpChallengeResponse buildSilentChallenge(String rawEmail, OtpPurpose purpose) {
        String email = normalizeEmail(rawEmail);
        int expirationSeconds = Math.max(60, otpProperties.getExpirationSeconds());
        int cooldownSeconds = Math.max(1, otpProperties.getResendCooldownSeconds());
        return OtpChallengeResponse.builder()
                .maskedEmail(maskEmail(email))
                .purpose(purpose.name())
                .expiresInSeconds(expirationSeconds)
                .resendAfterSeconds(cooldownSeconds)
                .build();
    }

    private void verifyAndConsumeEntity(EmailOtp otp, String rawCode) {
        String code = rawCode != null ? rawCode.trim() : "";
        LocalDateTime now = LocalDateTime.now();

        if (otp.getConsumedAt() != null) {
            throw new BadRequestException("Verification code has already been used. Please request a new code.");
        }
        if (otp.getExpiresAt() == null || !otp.getExpiresAt().isAfter(now)) {
            throw new BadRequestException("Verification code has expired. Please request a new code.");
        }

        int currentAttempts = otp.getAttempts() != null ? otp.getAttempts() : 0;
        int maxAttempts = otp.getMaxAttempts() != null ? otp.getMaxAttempts() : otpProperties.getMaxAttempts();
        if (currentAttempts >= maxAttempts) {
            throw new BadRequestException("Maximum verification attempts exceeded. Please request a new code.");
        }

        if (code.isBlank() || !passwordEncoder.matches(code, otp.getCodeHash())) {
            int nextAttempts = currentAttempts + 1;
            boolean exhausted = nextAttempts >= maxAttempts;
            persistFailedAttempt(otp.getId(), otp, nextAttempts, exhausted ? now : null);
            if (exhausted) {
                throw new BadRequestException("Maximum verification attempts exceeded. Please request a new code.");
            }
            int remaining = maxAttempts - nextAttempts;
            throw new BadRequestException("Invalid verification code (" + remaining + " attempt(s) remaining).");
        }

        otp.setConsumedAt(now);
        emailOtpRepository.save(otp);
    }

    private void persistFailedAttempt(Long otpId, EmailOtp fallbackEntity, int nextAttempts, LocalDateTime consumedAt) {
        PlatformTransactionManager txManager = transactionManagerProvider != null
                ? transactionManagerProvider.getIfAvailable()
                : null;
        if (txManager != null && otpId != null) {
            TransactionTemplate txTemplate = new TransactionTemplate(txManager);
            txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            txTemplate.executeWithoutResult(status -> emailOtpRepository.findById(otpId).ifPresent(entity -> {
                entity.setAttempts(nextAttempts);
                if (consumedAt != null) {
                    entity.setConsumedAt(consumedAt);
                }
                emailOtpRepository.save(entity);
            }));
            return;
        }

        fallbackEntity.setAttempts(nextAttempts);
        if (consumedAt != null) {
            fallbackEntity.setConsumedAt(consumedAt);
        }
        emailOtpRepository.save(fallbackEntity);
    }

    private String normalizeEmail(String rawEmail) {
        if (rawEmail == null || rawEmail.trim().isEmpty()) {
            throw new BadRequestException("Email is required");
        }
        return rawEmail.trim().toLowerCase();
    }

    private String generateNumericCode() {
        return String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
    }

    private String generateChallengeToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
