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

    @Test
    @DisplayName("Trusted proxy CIDR ranges match IPv4 and IPv6 proxy hops cleanly")
    void trustedProxyCidrMatchingSupported() {
        RateLimitProperties props = new RateLimitProperties();
        props.setTrustedProxies(List.of("10.0.0.0/8", "172.16.0.0/12", "2001:db8:1::/48"));
        ClientIpResolver resolver = new ClientIpResolver(props);

        MockHttpServletRequest ipv4ViaCidr = new MockHttpServletRequest();
        ipv4ViaCidr.setRemoteAddr("10.24.8.12");
        ipv4ViaCidr.addHeader("X-Forwarded-For", "198.51.100.42, 172.20.1.9");
        assertThat(resolver.resolveClientIp(ipv4ViaCidr)).isEqualTo("198.51.100.42");

        MockHttpServletRequest ipv6ViaCidr = new MockHttpServletRequest();
        ipv6ViaCidr.setRemoteAddr("2001:db8:1::5");
        ipv6ViaCidr.addHeader("X-Forwarded-For", "2001:0DB8:85A3:0000:0000:8A2E:0370:7334");
        assertThat(resolver.resolveClientIp(ipv6ViaCidr)).isEqualTo("2001:db8:85a3::8a2e:370:7334");
    }

    @Test
    @DisplayName("IPv4-mapped IPv6 and scoped IPv6 addresses normalize consistently without DNS")
    void ipv4MappedAndScopedIpv6NormalizedConsistently() {
        ClientIpResolver resolver = new ClientIpResolver(Set.of("10.0.0.0/8", "fe80::/10"));

        MockHttpServletRequest mappedProxyReq = new MockHttpServletRequest();
        mappedProxyReq.setRemoteAddr("::ffff:10.0.0.5");
        mappedProxyReq.addHeader("X-Forwarded-For", "::FFFF:203.0.113.88");
        assertThat(resolver.resolveClientIp(mappedProxyReq)).isEqualTo("203.0.113.88");

        MockHttpServletRequest scopedIpv6Req = new MockHttpServletRequest();
        scopedIpv6Req.setRemoteAddr("fe80::1%eth0");
        scopedIpv6Req.addHeader("X-Forwarded-For", "fe80:0:0:0::42%ens5");
        assertThat(resolver.resolveClientIp(scopedIpv6Req)).isEqualTo("fe80::42");

        MockHttpServletRequest directIpv6Req1 = new MockHttpServletRequest();
        directIpv6Req1.setRemoteAddr("0:0:0:0:0:0:0:1");
        assertThat(resolver.resolveClientIp(directIpv6Req1)).isEqualTo("::1");
        assertThat(resolver.normalizeIp("2001:db8:0:0:1:0:0:1")).isEqualTo("2001:db8::1:0:0:1");
    }

    @Test
    @DisplayName("Multiple X-Forwarded-For header lines are flattened right-to-left")
    void multipleForwardedHeadersHandledRightToLeft() {
        ClientIpResolver resolver = new ClientIpResolver(Set.of("10.0.0.0/8"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "198.51.100.10");
        request.addHeader("X-Forwarded-For", "10.0.0.2");

        assertThat(resolver.resolveClientIp(request)).isEqualTo("198.51.100.10");
    }

    @Test
    @DisplayName("Distinct malformed remoteAddr values do not collapse into a single shared key")
    void distinctMalformedRemoteAddressesDoNotCollapse() {
        ClientIpResolver resolver = new ClientIpResolver(Set.of("10.0.0.1"));

        MockHttpServletRequest reqA = new MockHttpServletRequest();
        reqA.setRemoteAddr("not-an-ip-alpha");
        reqA.addHeader("X-Forwarded-For", "1.1.1.1");

        MockHttpServletRequest reqB = new MockHttpServletRequest();
        reqB.setRemoteAddr("not-an-ip-beta");
        reqB.addHeader("X-Forwarded-For", "1.1.1.1");

        String keyA = resolver.resolveClientIp(reqA);
        String keyB = resolver.resolveClientIp(reqB);
        String keyARepeat = resolver.resolveClientIp(reqA);

        assertThat(keyA).startsWith("malformed:");
        assertThat(keyB).startsWith("malformed:");
        assertThat(keyA).isNotEqualTo(keyB);
        assertThat(keyA).isEqualTo(keyARepeat);
        assertThat(resolver.isValidIp("999.999.999.999")).isFalse();
        assertThat(resolver.isValidIp("2001:db8:::1")).isFalse();
    }
}
