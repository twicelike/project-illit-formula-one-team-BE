package project.illit.smedia.payment.service;

import org.springframework.stereotype.Component;
import project.illit.smedia.common.exception.BadRequestException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Verifies Stripe-Signature headers (t=...,v1=...) using HMAC-SHA256 and constant-time comparison.
 */
@Component
public class StripeWebhookVerifier {

    private static final String HMAC_SHA256 = "HmacSHA256";

    public void verifySignature(
            String payload,
            String signatureHeader,
            String webhookSecret,
            long toleranceSeconds
    ) {
        verifySignatureAt(payload, signatureHeader, webhookSecret, toleranceSeconds, Instant.now().getEpochSecond());
    }

    public void verifySignatureAt(
            String payload,
            String signatureHeader,
            String webhookSecret,
            long toleranceSeconds,
            long currentEpochSeconds
    ) {
        if (payload == null) {
            throw new BadRequestException("Webhook payload is missing");
        }
        if (signatureHeader == null || signatureHeader.isBlank()) {
            throw new BadRequestException("Missing Stripe-Signature header");
        }
        if (webhookSecret == null || webhookSecret.isBlank()) {
            throw new BadRequestException("Stripe webhook secret is not configured");
        }

        Long timestamp = null;
        List<String> signatures = new ArrayList<>();
        for (String part : signatureHeader.split(",")) {
            String trimmed = part.trim();
            int eqIdx = trimmed.indexOf('=');
            if (eqIdx <= 0) {
                continue;
            }
            String key = trimmed.substring(0, eqIdx).trim();
            String value = trimmed.substring(eqIdx + 1).trim();
            if ("t".equals(key)) {
                try {
                    timestamp = Long.parseLong(value);
                } catch (NumberFormatException ex) {
                    throw new BadRequestException("Invalid timestamp in Stripe-Signature header");
                }
            } else if ("v1".equals(key) && !value.isEmpty()) {
                signatures.add(value);
            }
        }

        if (timestamp == null || signatures.isEmpty()) {
            throw new BadRequestException("Malformed Stripe-Signature header");
        }

        if (toleranceSeconds > 0 && Math.abs(currentEpochSeconds - timestamp) > toleranceSeconds) {
            throw new BadRequestException("Stripe webhook timestamp outside allowed tolerance");
        }

        String signedPayload = timestamp + "." + payload;
        String expectedHex = computeHmacSha256Hex(webhookSecret, signedPayload);
        byte[] expectedBytes = expectedHex.getBytes(StandardCharsets.UTF_8);

        boolean matched = signatures.stream().anyMatch(sig ->
                MessageDigest.isEqual(expectedBytes, sig.getBytes(StandardCharsets.UTF_8))
        );
        if (!matched) {
            throw new BadRequestException("Invalid Stripe webhook signature");
        }
    }

    public static String computeHmacSha256Hex(String secret, String message) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256);
            mac.init(keySpec);
            byte[] raw = mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(raw.length * 2);
            for (byte b : raw) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 signature", ex);
        }
    }
}
