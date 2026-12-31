package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThat;

import com.mani.shortener.config.CorrelationIdFilter;
import com.mani.shortener.security.SecurityHeadersFilter;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class SecurityHeadersAndCorrelationIdFilterTest {

    @Test
    void shouldAttachSecurityHeaders() throws Exception {
        SecurityHeadersFilter filter = new SecurityHeadersFilter();
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/6LAze");
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilter(req, res, new MockFilterChain());

        assertThat(res.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(res.getHeader("X-Frame-Options")).isEqualTo("DENY");
        assertThat(res.getHeader("Referrer-Policy")).isEqualTo("no-referrer");
        assertThat(res.getHeader("Strict-Transport-Security")).isNull();

        MockHttpServletRequest httpsReq = new MockHttpServletRequest("GET", "/6LAze");
        httpsReq.addHeader("X-Forwarded-Proto", "https");
        MockHttpServletResponse httpsRes = new MockHttpServletResponse();
        filter.doFilter(httpsReq, httpsRes, new MockFilterChain());
        assertThat(httpsRes.getHeader("Strict-Transport-Security"))
                .isEqualTo("max-age=31536000; includeSubDomains");
    }

    @Test
    void shouldPropagateOrGenerateCorrelationId() throws Exception {
        CorrelationIdFilter filter = new CorrelationIdFilter();

        MockHttpServletRequest reqWithId = new MockHttpServletRequest("GET", "/6LAze");
        reqWithId.addHeader("X-Request-Id", "req-abc-123");
        MockHttpServletResponse resWithId = new MockHttpServletResponse();
        filter.doFilter(reqWithId, resWithId, new MockFilterChain());
        assertThat(resWithId.getHeader("X-Request-Id")).isEqualTo("req-abc-123");

        MockHttpServletRequest reqWithoutId = new MockHttpServletRequest("GET", "/6LAze");
        MockHttpServletResponse resWithoutId = new MockHttpServletResponse();
        filter.doFilter(reqWithoutId, resWithoutId, new MockFilterChain());
        assertThat(resWithoutId.getHeader("X-Request-Id")).isNotBlank();
    }
}
