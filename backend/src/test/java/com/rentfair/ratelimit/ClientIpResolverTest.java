package com.rentfair.ratelimit;

import com.rentfair.config.RateLimitProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ClientIpResolverTest {

    @Test
    @DisplayName("Direct connection without trusted proxies uses remoteAddr and ignores X-Forwarded-For")
    void directConnectionIgnoresForwardedHeader() {
        RateLimitProperties props = new RateLimitProperties();
        props.setTrustedProxies(List.of()); // No trusted proxies
        ClientIpResolver resolver = new ClientIpResolver(props);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.25");
        request.addHeader("X-Forwarded-For", "203.0.113.195, 10.0.0.1");

        String resolved = resolver.resolveClientIp(request);
        assertThat(resolved).isEqualTo("198.51.100.25");
    }

    @Test
    @DisplayName("Untrusted peer sending spoofed X-Forwarded-For is ignored")
    void untrustedPeerSpoofedHeaderIgnored() {
        RateLimitProperties props = new RateLimitProperties();
        props.setTrustedProxies(List.of("10.0.0.1", "10.0.0.2"));
        ClientIpResolver resolver = new ClientIpResolver(props);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.50"); // Not in trustedProxies
        request.addHeader("X-Forwarded-For", "1.1.1.1");

        String resolved = resolver.resolveClientIp(request);
        assertThat(resolved).isEqualTo("198.51.100.50");
    }

    @Test
    @DisplayName("Trusted proxy peer with single client IP in X-Forwarded-For extracts client IP")
    void trustedProxySingleHopExtractsClientIp() {
        RateLimitProperties props = new RateLimitProperties();
        props.setTrustedProxies(List.of("10.0.0.1"));
        ClientIpResolver resolver = new ClientIpResolver(props);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "203.0.113.55");

        String resolved = resolver.resolveClientIp(request);
        assertThat(resolved).isEqualTo("203.0.113.55");
    }

    @Test
    @DisplayName("Trusted proxy chain traverses right-to-left and ignores client-prepended spoofed IPs")
    void trustedProxyChainIgnoresClientSpoofedPrependedIp() {
        RateLimitProperties props = new RateLimitProperties();
        props.setTrustedProxies(List.of("10.0.0.1", "10.0.0.2"));
        ClientIpResolver resolver = new ClientIpResolver(props);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        // Attacker prepends "8.8.8.8", their real IP is "198.51.100.77", routed via "10.0.0.2" -> "10.0.0.1"
        request.addHeader("X-Forwarded-For", "8.8.8.8, 198.51.100.77, 10.0.0.2");

        String resolved = resolver.resolveClientIp(request);
        assertThat(resolved).isEqualTo("198.51.100.77");
    }

    @Test
    @DisplayName("Malformed IP in X-Forwarded-For safely falls back to remoteAddr")
    void malformedIpInForwardedHeaderFallsBack() {
        RateLimitProperties props = new RateLimitProperties();
        props.setTrustedProxies(List.of("10.0.0.1"));
        ClientIpResolver resolver = new ClientIpResolver(props);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "'; DROP TABLE users; --");

        String resolved = resolver.resolveClientIp(request);
        assertThat(resolved).isEqualTo("10.0.0.1");
    }

    @Test
    @DisplayName("Valid IPv6 addresses are accepted")
    void validIpv6Supported() {
        ClientIpResolver resolver = new ClientIpResolver(Set.of("10.0.0.1"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "2001:db8:85a3::8a2e:370:7334");

        String resolved = resolver.resolveClientIp(request);
        assertThat(resolved).isEqualTo("2001:db8:85a3::8a2e:370:7334");
    }

    @Test
    @DisplayName("Empty or null remoteAddr returns unknown")
    void emptyRemoteAddrReturnsUnknown() {
        ClientIpResolver resolver = new ClientIpResolver(Set.of());

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("");

        String resolved = resolver.resolveClientIp(request);
        assertThat(resolved).isEqualTo("unknown");
    }
}
