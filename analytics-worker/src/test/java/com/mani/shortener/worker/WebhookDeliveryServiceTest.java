package com.mani.shortener.worker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class WebhookDeliveryServiceTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "http://example.com/hook",
            "https://user:pass@example.com/hook",
            "https://127.0.0.1/hook",
            "https://100.64.0.1/hook",
            "https://0.0.0.0/hook",
            "https://[fc00::1]/hook",
            "https://[::ffff:127.0.0.1]/hook"
    })
    void rejectsUnsafeWebhookTargetsAtDeliveryTime(String url) {
        assertThatThrownBy(() -> WebhookDeliveryService.verifyPublicTarget(url))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void computesDeterministicHmacSha256Signature() {
        String sig1 = WebhookDeliveryService.signPayload("test-secret", 1735600000L, "{\"shortCode\":\"6LAze\"}");
        String sig2 = WebhookDeliveryService.signPayload("test-secret", 1735600000L, "{\"shortCode\":\"6LAze\"}");
        String sigDiff = WebhookDeliveryService.signPayload("other-secret", 1735600000L, "{\"shortCode\":\"6LAze\"}");

        assertThat(sig1).startsWith("sha256=").hasSize(71);
        assertThat(sig1).isEqualTo(sig2);
        assertThat(sig1).isNotEqualTo(sigDiff);
    }

    @Test
    void deliversSignedWebhookWithTimestampAndSignatureHeaders() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        WebhookDeliveryService service = new WebhookDeliveryService(builder.build(), new ObjectMapper(), "my-secret");

        server.expect(requestTo("https://93.184.216.34/hook"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-RapidURL-Timestamp", Matchers.matchesPattern("\\d+")))
                .andExpect(header("X-RapidURL-Signature", Matchers.startsWith("sha256=")))
                .andRespond(withSuccess());

        service.deliver("https://93.184.216.34/hook", "6LAze", 100L, 50L);
        server.verify();
    }
}
