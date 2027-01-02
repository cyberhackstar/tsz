package in.sweatzone.billing;

import static in.sweatzone.security.Access.bad;
import com.fasterxml.jackson.databind.JsonNode;
import in.sweatzone.domain.Renewal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Duration;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;

@Component
public class PaymentLinks {
    private final RestClient client;
    private final String webhookSecret;
    private final boolean enabled;

    public PaymentLinks(@Value("${RAZORPAY_KEY_ID:}") String key,
                        @Value("${RAZORPAY_KEY_SECRET:}") String secret,
                        @Value("${RAZORPAY_WEBHOOK_SECRET:}") String webhook) {
        this.webhookSecret = webhook;
        this.enabled = !key.isBlank() && !secret.isBlank() && !webhook.isBlank();
        if (!enabled && !(key.isBlank() && secret.isBlank() && webhook.isBlank())) {
            throw new IllegalStateException("Configure all three Razorpay credentials or leave them all blank");
        }
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(6));
        client = RestClient.builder().baseUrl("https://api.razorpay.com/v1/payment_links")
            .requestFactory(factory).defaultHeaders(h -> h.setBasicAuth(key,secret)).build();
    }

    public boolean enabled() { return enabled; }

    public JsonNode create(Renewal renewal) {
        checkEnabled();
        try {
            var result = client.post().body(Map.of(
                "amount", renewal.getRupees()*100L, "currency","INR", "accept_partial",false,
                "description","The Sweat Zone - " + renewal.getPlanName(),
                "reference_id",renewal.getReference(),
                "expire_by",renewal.getCreatedAt().plusSeconds(1800).getEpochSecond()
            )).retrieve().body(JsonNode.class);
            if (result == null || !result.path("id").asText().matches("plink_[a-zA-Z0-9]+") ||
                    !result.path("status").asText().equals("created")) throw unavailable();
            var url = URI.create(result.path("short_url").asText());
            if (!"https".equals(url.getScheme()) || url.getHost()==null ||
                    !Set.of("rzp.io","rzp.in","razorpay.com","pages.razorpay.com").contains(url.getHost())) {
                throw unavailable();
            }
            return result;
        } catch (RestClientException | IllegalArgumentException error) {
            throw unavailable();
        }
    }

    public JsonNode fetch(String linkId) {
        checkEnabled();
        try {
            var result = client.get().uri("/{id}",linkId).retrieve().body(JsonNode.class);
            if (result==null) throw unavailable();
            return result;
        } catch (RestClientException error) { throw unavailable(); }
    }

    public void verify(byte[] raw, String signature) {
        checkEnabled();
        if (signature == null || !signature.matches("[0-9a-fA-F]{64}")) throw bad("Invalid webhook signature");
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            if (!MessageDigest.isEqual(mac.doFinal(raw), HexFormat.of().parseHex(signature))) {
                throw bad("Invalid webhook signature");
            }
        } catch (GeneralSecurityException error) { throw new IllegalStateException(error); }
    }

    private void checkEnabled() {
        if (!enabled) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Online renewals are disabled");
    }

    private ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not confirm the payment link. Try again or contact the desk.");
    }
}
