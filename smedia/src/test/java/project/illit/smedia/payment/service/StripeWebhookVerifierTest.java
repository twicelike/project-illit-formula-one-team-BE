package project.illit.smedia.payment.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import project.illit.smedia.common.exception.BadRequestException;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StripeWebhookVerifierTest {

    private static final String SECRET = "whsec_test_secret_123456";
    private StripeWebhookVerifier verifier;

    @BeforeEach
    void setUp() {
        verifier = new StripeWebhookVerifier();
    }

    @Test
    void verifySignatureAcceptsValidHeaderWithinTolerance() {
        long ts = 1_700_000_000L;
        String payload = "{\"id\":\"evt_1\",\"type\":\"checkout.session.completed\"}";
        String sig = StripeWebhookVerifier.computeHmacSha256Hex(SECRET, ts + "." + payload);
        String header = "t=" + ts + ",v1=" + sig;

        assertThatCode(() -> verifier.verifySignatureAt(payload, header, SECRET, 300, ts + 60))
                .doesNotThrowAnyException();
    }

    @Test
    void verifySignatureAcceptsWhenMultipleV1SignaturesIncludeValidOne() {
        long ts = 1_700_000_000L;
        String payload = "{\"type\":\"checkout.session.completed\"}";
        String validSig = StripeWebhookVerifier.computeHmacSha256Hex(SECRET, ts + "." + payload);
        String header = "t=" + ts + ",v1=deadbeef,v1=" + validSig;

        assertThatCode(() -> verifier.verifySignatureAt(payload, header, SECRET, 300, ts))
                .doesNotThrowAnyException();
    }

    @Test
    void verifySignatureRejectsTamperedPayload() {
        long ts = 1_700_000_000L;
        String sig = StripeWebhookVerifier.computeHmacSha256Hex(SECRET, ts + ".{\"amount\":2500}");
        String header = "t=" + ts + ",v1=" + sig;

        assertThatThrownBy(() -> verifier.verifySignatureAt("{\"amount\":100}", header, SECRET, 300, ts))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Invalid Stripe webhook signature");
    }

    @Test
    void verifySignatureRejectsExpiredTimestamp() {
        long ts = 1_700_000_000L;
        String payload = "{\"type\":\"checkout.session.completed\"}";
        String sig = StripeWebhookVerifier.computeHmacSha256Hex(SECRET, ts + "." + payload);
        String header = "t=" + ts + ",v1=" + sig;

        assertThatThrownBy(() -> verifier.verifySignatureAt(payload, header, SECRET, 300, ts + 600))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("tolerance");
    }

    @Test
    void verifySignatureRejectsMissingHeaderOrUnconfiguredSecret() {
        assertThatThrownBy(() -> verifier.verifySignatureAt("{}", null, SECRET, 300, 1000))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Missing Stripe-Signature");

        assertThatThrownBy(() -> verifier.verifySignatureAt("{}", "t=1,v1=abc", "", 300, 1))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("not configured");
    }
}
