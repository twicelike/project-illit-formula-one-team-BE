package project.illit.smedia.payment.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import project.illit.smedia.common.exception.AppException;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.payment.config.StripeProperties;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

/**
 * Lightweight Stripe REST API client using Spring RestClient + Jackson 3.
 */
@Component
public class StripeApiClient {

    private final StripeProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    @Autowired
    public StripeApiClient(StripeProperties properties, ObjectMapper objectMapper) {
        this(properties, objectMapper, RestClient.create());
    }

    public StripeApiClient(StripeProperties properties, ObjectMapper objectMapper, RestClient restClient) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.restClient = restClient;
    }

    public record StripeSessionResult(
            String id,
            String url,
            String status,
            String paymentStatus,
            String paymentIntentId,
            Long amountTotal
    ) {
    }

    public StripeSessionResult createCheckoutSession(
            String itemName,
            String itemDescription,
            int unitAmountCents,
            String successUrl,
            String cancelUrl,
            long expiresAtEpochSeconds,
            String clientReferenceId,
            String idempotencyKey,
            Map<String, String> metadata
    ) {
        ensureSecretConfigured();

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("mode", "payment");
        form.add("success_url", successUrl);
        form.add("cancel_url", cancelUrl);
        form.add("expires_at", String.valueOf(expiresAtEpochSeconds));
        if (clientReferenceId != null && !clientReferenceId.isBlank()) {
            form.add("client_reference_id", clientReferenceId);
        }
        form.add("line_items[0][price_data][currency]", "usd");
        form.add("line_items[0][price_data][unit_amount]", String.valueOf(unitAmountCents));
        form.add("line_items[0][price_data][product_data][name]", itemName);
        if (itemDescription != null && !itemDescription.isBlank()) {
            form.add("line_items[0][price_data][product_data][description]", itemDescription);
        }
        form.add("line_items[0][quantity]", "1");

        if (metadata != null) {
            for (Map.Entry<String, String> entry : metadata.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    form.add("metadata[" + entry.getKey() + "]", entry.getValue());
                }
            }
        }

        String raw = postForm("/checkout/sessions", form, idempotencyKey);
        return parseSessionResult(raw);
    }

    public StripeSessionResult retrieveCheckoutSession(String sessionId) {
        ensureSecretConfigured();
        try {
            String raw = restClient.get()
                    .uri(properties.normalizedApiBaseUrl() + "/checkout/sessions/" + sessionId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getSecretKey().trim())
                    .retrieve()
                    .body(String.class);
            return parseSessionResult(raw);
        } catch (RestClientResponseException ex) {
            throw translateStripeHttpError(ex, "Failed to retrieve Stripe Checkout session");
        } catch (RestClientException ex) {
            throw new AppException(HttpStatus.BAD_GATEWAY, "Unable to reach Stripe API: " + ex.getMessage());
        }
    }

    public String createRefund(String paymentIntentId, String idempotencyKey, String reason) {
        ensureSecretConfigured();
        if (paymentIntentId == null || paymentIntentId.isBlank()) {
            throw new BadRequestException("paymentIntentId is required for Stripe refund");
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("payment_intent", paymentIntentId.trim());
        form.add("reason", "requested_by_customer");
        if (reason != null && !reason.isBlank()) {
            form.add("metadata[cancel_reason]", reason.trim().substring(0, Math.min(reason.trim().length(), 400)));
        }

        String raw = postForm("/refunds", form, idempotencyKey);
        JsonNode root = parseJson(raw);
        return root.path("id").asString("");
    }

    private String postForm(String path, MultiValueMap<String, String> form, String idempotencyKey) {
        try {
            RestClient.RequestBodySpec spec = restClient.post()
                    .uri(properties.normalizedApiBaseUrl() + path)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getSecretKey().trim())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED);
            if (idempotencyKey != null && !idempotencyKey.isBlank()) {
                spec.header("Idempotency-Key", idempotencyKey.trim());
            }
            return spec.body(form)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException ex) {
            throw translateStripeHttpError(ex, "Stripe API request failed");
        } catch (RestClientException ex) {
            throw new AppException(HttpStatus.BAD_GATEWAY, "Unable to reach Stripe API: " + ex.getMessage());
        }
    }

    private StripeSessionResult parseSessionResult(String raw) {
        JsonNode root = parseJson(raw);
        String id = root.path("id").asString("");
        if (id.isBlank()) {
            throw new AppException(HttpStatus.BAD_GATEWAY, "Stripe response did not include a session id");
        }
        String url = nullableText(root.path("url"));
        String status = nullableText(root.path("status"));
        String paymentStatus = nullableText(root.path("payment_status"));
        String paymentIntentId = null;
        JsonNode piNode = root.path("payment_intent");
        if (piNode.isObject()) {
            paymentIntentId = nullableText(piNode.path("id"));
        } else {
            paymentIntentId = nullableText(piNode);
        }
        Long amountTotal = root.path("amount_total").isNumber() ? root.path("amount_total").asLong() : null;
        return new StripeSessionResult(id, url, status, paymentStatus, paymentIntentId, amountTotal);
    }

    private JsonNode parseJson(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new AppException(HttpStatus.BAD_GATEWAY, "Empty response received from Stripe API");
        }
        try {
            return objectMapper.readTree(raw);
        } catch (Exception ex) {
            throw new AppException(HttpStatus.BAD_GATEWAY, "Failed to parse Stripe API JSON response");
        }
    }

    private AppException translateStripeHttpError(RestClientResponseException ex, String fallbackMessage) {
        String stripeMsg = fallbackMessage;
        try {
            String body = ex.getResponseBodyAsString();
            if (!body.isBlank()) {
                JsonNode errNode = objectMapper.readTree(body).path("error").path("message");
                String parsed = nullableText(errNode);
                if (parsed != null) {
                    stripeMsg = "Stripe error: " + parsed;
                }
            }
        } catch (Exception ignored) {
            // Keep fallback message
        }
        HttpStatus status = ex.getStatusCode().value() == 400
                ? HttpStatus.BAD_REQUEST
                : HttpStatus.BAD_GATEWAY;
        return new AppException(status, stripeMsg);
    }

    private String nullableText(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String val = node.asString("");
        return val.isBlank() ? null : val;
    }

    private void ensureSecretConfigured() {
        if (!properties.isSecretKeyConfigured()) {
            throw new AppException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Stripe secret key is not configured on the backend"
            );
        }
    }
}
