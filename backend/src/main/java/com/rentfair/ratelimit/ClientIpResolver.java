package com.rentfair.ratelimit;

import com.rentfair.config.RateLimitProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Defensive client IP address resolver.
 * <p>
 * Security rules:
 * 1. Never blindly trust X-Forwarded-For headers from untrusted connections.
 * 2. Only inspect X-Forwarded-For if the immediate peer socket (request.getRemoteAddr())
 *    is in the explicitly configured trusted-proxies list.
 * 3. Validate IP address syntax (strict IPv4 / IPv6 validation) to prevent header injection attacks.
 * 4. Traverse X-Forwarded-For from right to left, stripping trusted proxy hops to find
 *    the first untrusted client IP preceding the trusted proxy perimeter.
 * 5. If no trusted proxies are configured, or if the immediate peer is untrusted,
 *    strictly return request.getRemoteAddr().
 */
@Component
public class ClientIpResolver {

    private static final Logger log = LoggerFactory.getLogger(ClientIpResolver.class);

    private static final Pattern IPV4_PATTERN = Pattern.compile(
            "^(25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\." +
            "(25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\." +
            "(25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\." +
            "(25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)$"
    );

    private static final Pattern IPV6_PATTERN = Pattern.compile(
            "^([0-9a-fA-F]{1,4}:){7}[0-9a-fA-F]{1,4}$|" +
            "^(([0-9a-fA-F]{1,4}:){0,6}[0-9a-fA-F]{1,4})?::(([0-9a-fA-F]{1,4}:){0,6}[0-9a-fA-F]{1,4})?$"
    );

    private final Set<String> trustedProxies;

    @org.springframework.beans.factory.annotation.Autowired
    public ClientIpResolver(RateLimitProperties properties) {
        List<String> proxies = properties.getTrustedProxies();
        if (proxies == null || proxies.isEmpty()) {
            this.trustedProxies = Collections.emptySet();
        } else {
            this.trustedProxies = new HashSet<>(proxies.stream()
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList());
        }
    }

    public ClientIpResolver(Set<String> trustedProxies) {
        this.trustedProxies = trustedProxies != null ? trustedProxies : Collections.emptySet();
    }

    /**
     * Resolves the client IP address from the request in a spoof-resistant manner.
     */
    public String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        if (remoteAddr == null || remoteAddr.isBlank()) {
            return "unknown";
        }

        remoteAddr = remoteAddr.trim();

        // If the immediate peer socket is not in the trusted proxies set,
        // ignore all forwarded headers completely (prevents client header spoofing).
        if (trustedProxies.isEmpty() || !trustedProxies.contains(remoteAddr)) {
            return isValidIp(remoteAddr) ? remoteAddr : "malformed";
        }

        // Immediate peer is trusted: inspect X-Forwarded-For
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor == null || xForwardedFor.isBlank()) {
            return isValidIp(remoteAddr) ? remoteAddr : "malformed";
        }

        List<String> hops = Arrays.stream(xForwardedFor.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();

        if (hops.isEmpty()) {
            return isValidIp(remoteAddr) ? remoteAddr : "malformed";
        }

        // Traverse right-to-left: the first untrusted IP from the right is the edge client
        for (int i = hops.size() - 1; i >= 0; i--) {
            String hop = hops.get(i);
            if (!trustedProxies.contains(hop)) {
                if (isValidIp(hop)) {
                    return hop;
                } else {
                    log.warn("Malformed IP detected in X-Forwarded-For hop: '{}'. Falling back to peer address.", hop);
                    return isValidIp(remoteAddr) ? remoteAddr : "malformed";
                }
            }
        }

        // All hops in X-Forwarded-For were in trustedProxies: take the leftmost valid IP, or fallback to remoteAddr
        String leftmost = hops.get(0);
        return isValidIp(leftmost) ? leftmost : (isValidIp(remoteAddr) ? remoteAddr : "malformed");
    }

    /**
     * Checks if a string is a valid IPv4 or IPv6 address.
     */
    public boolean isValidIp(String ip) {
        if (ip == null || ip.isBlank()) {
            return false;
        }
        String trimmed = ip.trim();
        return IPV4_PATTERN.matcher(trimmed).matches() || IPV6_PATTERN.matcher(trimmed).matches();
    }
}
