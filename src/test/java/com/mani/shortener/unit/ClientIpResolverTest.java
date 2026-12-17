package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThat;

import com.mani.shortener.security.ClientIpResolver;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientIpResolverTest {

    private final ClientIpResolver resolver = new ClientIpResolver("127.0.0.1/32,172.16.0.0/12");

    @Test
    void shouldUseForwardedIpWhenRemoteAddrIsTrustedProxy() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("172.18.0.5");
        req.addHeader("X-Forwarded-For", "203.0.113.9, 172.18.0.5");

        assertThat(resolver.resolve(req)).isEqualTo("203.0.113.9");
    }

    @Test
    void shouldIgnoreSpoofedForwardedHeaderFromUntrustedClient() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("198.51.100.42");
        req.addHeader("X-Forwarded-For", "1.2.3.4");
        req.addHeader("X-Real-IP", "5.6.7.8");

        assertThat(resolver.resolve(req)).isEqualTo("198.51.100.42");
    }

    @Test
    void shouldSelectRightMostUntrustedIpWhenClientSpoofsLeftMostEntry() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("127.0.0.1");
        req.addHeader("X-Forwarded-For", "8.8.8.8, 198.51.100.77, 172.18.0.2");

        assertThat(resolver.resolve(req)).isEqualTo("198.51.100.77");
    }
}
