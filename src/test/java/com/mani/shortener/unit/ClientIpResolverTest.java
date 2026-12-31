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

    @Test
    void shouldHonorCfConnectingIpOnlyFromTrustedProxyAndRejectInvalidValues() {
        MockHttpServletRequest trustedReq = new MockHttpServletRequest();
        trustedReq.setRemoteAddr("172.18.0.5");
        trustedReq.addHeader("CF-Connecting-IP", "203.0.113.88");
        trustedReq.addHeader("X-Forwarded-For", "198.51.100.1");
        assertThat(resolver.resolve(trustedReq)).isEqualTo("203.0.113.88");

        MockHttpServletRequest spoofedReq = new MockHttpServletRequest();
        spoofedReq.setRemoteAddr("198.51.100.42");
        spoofedReq.addHeader("CF-Connecting-IP", "1.1.1.1");
        assertThat(resolver.resolve(spoofedReq)).isEqualTo("198.51.100.42");

        MockHttpServletRequest malformedCfReq = new MockHttpServletRequest();
        malformedCfReq.setRemoteAddr("172.18.0.5");
        malformedCfReq.addHeader("CF-Connecting-IP", "evil.example.com:8080");
        malformedCfReq.addHeader("X-Forwarded-For", "203.0.113.99");
        assertThat(resolver.resolve(malformedCfReq)).isEqualTo("203.0.113.99");

        MockHttpServletRequest intCfReq = new MockHttpServletRequest();
        intCfReq.setRemoteAddr("172.18.0.5");
        intCfReq.addHeader("CF-Connecting-IP", "12345");
        assertThat(resolver.resolve(intCfReq)).isEqualTo("172.18.0.5");
    }

    @Test
    void shouldRejectMalformedXForwardedForAndXRealIpAndFallbackToRemoteAddr() {
        MockHttpServletRequest malformedXff = new MockHttpServletRequest();
        malformedXff.setRemoteAddr("172.18.0.5");
        malformedXff.addHeader("X-Forwarded-For", "evil.example.com, not-an-ip");
        malformedXff.addHeader("X-Real-IP", "bad-header\nvalue");
        assertThat(resolver.resolve(malformedXff)).isEqualTo("172.18.0.5");

        MockHttpServletRequest mixedXff = new MockHttpServletRequest();
        mixedXff.setRemoteAddr("172.18.0.5");
        mixedXff.addHeader("X-Forwarded-For", "203.0.113.55, invalid-host");
        assertThat(resolver.resolve(mixedXff)).isEqualTo("203.0.113.55");
    }
}
