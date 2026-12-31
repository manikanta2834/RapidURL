package com.mani.shortener.worker;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Delivers spike webhooks with delivery-time SSRF verification, disabled redirects,
 * and optional HMAC-SHA256 payload signing.
 */
public class WebhookDeliveryService {

    private static final HexFormat HEX = HexFormat.of();
    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String signingSecret;

    public WebhookDeliveryService(String signingSecret) {
        this(buildNoRedirectRestClient(), new ObjectMapper(), signingSecret);
    }

    public WebhookDeliveryService(RestClient restClient, ObjectMapper objectMapper, String signingSecret) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
        this.signingSecret = signingSecret == null ? "" : signingSecret.trim();
    }

    public void deliver(String webhookUrl, String shortCode, long totalClicks, long thresholdClicks) {
        URI uri = verifyPublicTarget(webhookUrl);
        Instant now = Instant.now();
        long timestamp = now.getEpochSecond();

        String payload = serializePayload(Map.of(
                "shortCode", shortCode,
                "totalClicks", totalClicks,
                "thresholdClicks", thresholdClicks,
                "triggeredAt", now.toString()
        ));

        RestClient.RequestBodySpec req = restClient.post()
                .uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-RapidURL-Timestamp", String.valueOf(timestamp));

        if (!signingSecret.isEmpty()) {
            req.header("X-RapidURL-Signature", signPayload(signingSecret, timestamp, payload));
        }

        req.body(payload).retrieve().toBodilessEntity();
    }

    public static URI verifyPublicTarget(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalArgumentException("Webhook URL must not be blank");
        }
        URI uri = URI.create(rawUrl.trim());
        String scheme = uri.getScheme();
        if (scheme == null || !"https".equals(scheme.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Webhook URL must use https scheme");
        }
        if (uri.getRawUserInfo() != null) {
            throw new IllegalArgumentException("Webhook URL must not contain userinfo");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("Webhook URL must include a host");
        }

        try {
            for (InetAddress addr : InetAddress.getAllByName(host)) {
                if (isRestrictedAddress(addr)) {
                    throw new IllegalArgumentException("Webhook target resolved to a restricted IP address");
                }
            }
        } catch (UnknownHostException ex) {
            throw new IllegalArgumentException("Webhook host could not be resolved", ex);
        }
        return uri;
    }

    public static String signPayload(String secret, long timestampSeconds, String jsonBody) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((timestampSeconds + "." + jsonBody).getBytes(StandardCharsets.UTF_8));
            return "sha256=" + HEX.formatHex(digest);
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("Failed to sign webhook payload", ex);
        }
    }

    public static boolean isRestrictedAddress(InetAddress addr) {
        if (addr == null
                || addr.isLoopbackAddress()
                || addr.isSiteLocalAddress()
                || addr.isLinkLocalAddress()
                || addr.isAnyLocalAddress()
                || addr.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = addr.getAddress();
        if (bytes.length == 4) {
            int b0 = bytes[0] & 0xFF;
            int b1 = bytes[1] & 0xFF;
            return b0 == 0 || (b0 == 100 && (b1 & 0xC0) == 64);
        }
        if (bytes.length == 16) {
            if ((bytes[0] & 0xFE) == 0xFC) {
                return true;
            }
            boolean isMapped = true;
            for (int i = 0; i < 10; i++) {
                if (bytes[i] != 0) {
                    isMapped = false;
                    break;
                }
            }
            if (isMapped && (bytes[10] & 0xFF) == 0xFF && (bytes[11] & 0xFF) == 0xFF) {
                try {
                    return isRestrictedAddress(InetAddress.getByAddress(Arrays.copyOfRange(bytes, 12, 16)));
                } catch (UnknownHostException ignored) {
                    return true;
                }
            }
        }
        return false;
    }

    private String serializePayload(Map<String, Object> body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize webhook payload", ex);
        }
    }

    private static RestClient buildNoRedirectRestClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory() {
            @Override
            protected void prepareConnection(HttpURLConnection connection, String httpMethod) throws IOException {
                super.prepareConnection(connection, httpMethod);
                connection.setInstanceFollowRedirects(false);
            }
        };
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(2));
        return RestClient.builder().requestFactory(factory).build();
    }
}
