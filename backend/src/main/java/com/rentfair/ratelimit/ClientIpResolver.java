package com.rentfair.ratelimit;

import com.rentfair.config.RateLimitProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

/**
 * Defensive client IP address resolver.
 * <p>
 * Security rules:
 * 1. Never blindly trust X-Forwarded-For headers from untrusted connections.
 * 2. Only inspect X-Forwarded-For if the immediate peer socket (request.getRemoteAddr())
 *    matches an explicitly configured trusted proxy IP or CIDR block.
 * 3. Parse IP addresses strictly as numeric literals (no DNS lookups), normalizing IPv4,
 *    canonical RFC 5952 IPv6, IPv4-mapped IPv6 (unwrapped to IPv4), and scoped IPv6.
 * 4. Traverse X-Forwarded-For from right to left, stripping trusted proxy hops to find
 *    the first untrusted client IP preceding the trusted proxy perimeter.
 * 5. Never collapse distinct malformed peer addresses onto a single shared key.
 */
@Component
public class ClientIpResolver {

    private static final Logger log = LoggerFactory.getLogger(ClientIpResolver.class);

    private final List<TrustedProxyMatcher> trustedProxyMatchers;

    @Autowired
    public ClientIpResolver(RateLimitProperties properties) {
        List<String> proxies = properties != null ? properties.getTrustedProxies() : null;
        this.trustedProxyMatchers = compileTrustedProxies(proxies);
    }

    public ClientIpResolver(Set<String> trustedProxies) {
        this.trustedProxyMatchers = compileTrustedProxies(
                trustedProxies != null ? new ArrayList<>(trustedProxies) : Collections.emptyList()
        );
    }

    /**
     * Resolves and normalizes the client IP address from the request in a spoof-resistant manner.
     */
    public String resolveClientIp(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String remoteAddr = request.getRemoteAddr();
        if (remoteAddr == null || remoteAddr.isBlank()) {
            return "unknown";
        }

        String trimmedRemote = remoteAddr.trim();
        byte[] remoteBytes = parseAndUnwrapIp(trimmedRemote);

        // If the immediate peer socket is not a valid IP or not in trusted proxies,
        // ignore all forwarded headers completely (prevents client header spoofing).
        if (remoteBytes == null || trustedProxyMatchers.isEmpty() || !isTrustedProxy(remoteBytes)) {
            return remoteBytes != null ? formatCanonical(remoteBytes) : malformedBucketKey(trimmedRemote);
        }

        List<String> hops = extractForwardedHops(request);
        if (hops.isEmpty()) {
            return formatCanonical(remoteBytes);
        }

        // Traverse right-to-left: the first untrusted IP from the right is the edge client.
        for (int i = hops.size() - 1; i >= 0; i--) {
            String hop = hops.get(i);
            byte[] hopBytes = parseAndUnwrapIp(hop);
            if (hopBytes == null) {
                log.warn("Malformed IP detected in X-Forwarded-For hop; falling back to peer address.");
                return formatCanonical(remoteBytes);
            }
            if (!isTrustedProxy(hopBytes)) {
                return formatCanonical(hopBytes);
            }
        }

        // All hops in X-Forwarded-For were trusted: take the leftmost valid normalized IP, or fallback to peer.
        byte[] leftmostBytes = parseAndUnwrapIp(hops.get(0));
        return leftmostBytes != null ? formatCanonical(leftmostBytes) : formatCanonical(remoteBytes);
    }

    /**
     * Checks if a string is a valid IPv4, IPv6, or scoped IPv6 address literal.
     */
    public boolean isValidIp(String ip) {
        return parseAndUnwrapIp(ip) != null;
    }

    /**
     * Normalizes an IP address literal to canonical IPv4 or RFC 5952 IPv6 format,
     * unwrapping IPv4-mapped IPv6 and stripping IPv6 zone IDs. Returns null if invalid.
     */
    public String normalizeIp(String ip) {
        byte[] bytes = parseAndUnwrapIp(ip);
        return bytes != null ? formatCanonical(bytes) : null;
    }

    private boolean isTrustedProxy(byte[] ipBytes) {
        for (TrustedProxyMatcher matcher : trustedProxyMatchers) {
            if (matcher.matches(ipBytes)) {
                return true;
            }
        }
        return false;
    }

    private List<String> extractForwardedHops(HttpServletRequest request) {
        Enumeration<String> headerValues = request.getHeaders("X-Forwarded-For");
        if (headerValues == null) {
            String single = request.getHeader("X-Forwarded-For");
            if (single == null || single.isBlank()) {
                return Collections.emptyList();
            }
            List<String> hops = new ArrayList<>();
            for (String part : single.split(",")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    hops.add(trimmed);
                }
            }
            return hops;
        }

        List<String> hops = new ArrayList<>();
        while (headerValues.hasMoreElements()) {
            String headerValue = headerValues.nextElement();
            if (headerValue != null && !headerValue.isBlank()) {
                for (String part : headerValue.split(",")) {
                    String trimmed = part.trim();
                    if (!trimmed.isEmpty()) {
                        hops.add(trimmed);
                    }
                }
            }
        }
        return hops;
    }

    private static List<TrustedProxyMatcher> compileTrustedProxies(List<String> entries) {
        if (entries == null || entries.isEmpty()) {
            return Collections.emptyList();
        }
        List<TrustedProxyMatcher> matchers = new ArrayList<>();
        for (String entry : entries) {
            if (entry == null) {
                continue;
            }
            String trimmed = entry.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            TrustedProxyMatcher matcher = TrustedProxyMatcher.parse(trimmed);
            if (matcher != null) {
                matchers.add(matcher);
            } else {
                log.warn("Ignoring invalid trusted proxy configuration entry: '{}'", trimmed);
            }
        }
        return Collections.unmodifiableList(matchers);
    }

    private static String malformedBucketKey(String rawRemoteAddr) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawRemoteAddr.getBytes(StandardCharsets.UTF_8));
            return "malformed:" + HexFormat.of().formatHex(hash, 0, 6);
        } catch (NoSuchAlgorithmException e) {
            return "malformed:" + Integer.toHexString(rawRemoteAddr.hashCode());
        }
    }

    private static byte[] parseAndUnwrapIp(String rawIp) {
        if (rawIp == null || rawIp.isBlank()) {
            return null;
        }
        String candidate = rawIp.trim();
        if (candidate.contains(":")) {
            int zoneIndex = candidate.indexOf('%');
            if (zoneIndex != -1) {
                String zone = candidate.substring(zoneIndex + 1);
                if (zone.isEmpty() || !isValidZoneId(zone)) {
                    return null;
                }
                candidate = candidate.substring(0, zoneIndex);
            }
            byte[] ipv6 = parseIpv6Bytes(candidate);
            if (ipv6 == null) {
                return null;
            }
            if (isIpv4MappedIpv6(ipv6)) {
                byte[] ipv4 = new byte[4];
                System.arraycopy(ipv6, 12, ipv4, 0, 4);
                return ipv4;
            }
            return ipv6;
        }
        return parseIpv4Bytes(candidate);
    }

    private static boolean isValidZoneId(String zone) {
        for (int i = 0; i < zone.length(); i++) {
            char c = zone.charAt(i);
            boolean allowed = (c >= 'a' && c <= 'z')
                    || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9')
                    || c == '_' || c == '-' || c == '.';
            if (!allowed) {
                return false;
            }
        }
        return true;
    }

    private static boolean isIpv4MappedIpv6(byte[] bytes) {
        if (bytes.length != 16) {
            return false;
        }
        for (int i = 0; i < 10; i++) {
            if (bytes[i] != 0) {
                return false;
            }
        }
        return bytes[10] == (byte) 0xff && bytes[11] == (byte) 0xff;
    }

    private static byte[] parseIpv4Bytes(String input) {
        if (input == null || input.isEmpty()) {
            return null;
        }
        String[] parts = input.split("\\.", -1);
        if (parts.length != 4) {
            return null;
        }
        byte[] out = new byte[4];
        for (int i = 0; i < 4; i++) {
            String part = parts[i];
            if (part.isEmpty() || part.length() > 3) {
                return null;
            }
            if (part.length() > 1 && part.charAt(0) == '0') {
                return null;
            }
            int value = 0;
            for (int j = 0; j < part.length(); j++) {
                char c = part.charAt(j);
                if (c < '0' || c > '9') {
                    return null;
                }
                value = value * 10 + (c - '0');
            }
            if (value > 255) {
                return null;
            }
            out[i] = (byte) value;
        }
        return out;
    }

    private static byte[] parseIpv6Bytes(String input) {
        if (input == null || input.length() < 2) {
            return null;
        }
        int doubleColonIdx = input.indexOf("::");
        if (doubleColonIdx != -1 && input.indexOf("::", doubleColonIdx + 2) != -1) {
            return null;
        }

        String leftPart;
        String rightPart;
        if (doubleColonIdx != -1) {
            leftPart = input.substring(0, doubleColonIdx);
            rightPart = input.substring(doubleColonIdx + 2);
        } else {
            leftPart = input;
            rightPart = null;
        }

        List<Integer> leftGroups = parseIpv6SegmentList(leftPart, rightPart == null);
        if (leftGroups == null) {
            return null;
        }

        if (rightPart == null) {
            if (leftGroups.size() != 8) {
                return null;
            }
            return groupsToBytes(leftGroups);
        }

        List<Integer> rightGroups = parseIpv6SegmentList(rightPart, true);
        if (rightGroups == null) {
            return null;
        }

        int totalExisting = leftGroups.size() + rightGroups.size();
        if (totalExisting >= 8) {
            return null;
        }
        int zeroFill = 8 - totalExisting;
        List<Integer> allGroups = new ArrayList<>(8);
        allGroups.addAll(leftGroups);
        for (int i = 0; i < zeroFill; i++) {
            allGroups.add(0);
        }
        allGroups.addAll(rightGroups);
        return groupsToBytes(allGroups);
    }

    private static List<Integer> parseIpv6SegmentList(String segment, boolean allowTrailingIpv4) {
        if (segment.isEmpty()) {
            return Collections.emptyList();
        }
        String[] tokens = segment.split(":", -1);
        List<Integer> groups = new ArrayList<>(tokens.length + 1);
        for (int i = 0; i < tokens.length; i++) {
            String token = tokens[i];
            if (token.isEmpty()) {
                return null;
            }
            if (token.indexOf('.') != -1) {
                if (!allowTrailingIpv4 || i != tokens.length - 1) {
                    return null;
                }
                byte[] ipv4 = parseIpv4Bytes(token);
                if (ipv4 == null) {
                    return null;
                }
                groups.add(((ipv4[0] & 0xFF) << 8) | (ipv4[1] & 0xFF));
                groups.add(((ipv4[2] & 0xFF) << 8) | (ipv4[3] & 0xFF));
            } else {
                if (token.length() > 4) {
                    return null;
                }
                int val = 0;
                for (int j = 0; j < token.length(); j++) {
                    int digit = Character.digit(token.charAt(j), 16);
                    if (digit == -1) {
                        return null;
                    }
                    val = (val << 4) | digit;
                }
                groups.add(val);
            }
        }
        return groups;
    }

    private static byte[] groupsToBytes(List<Integer> groups) {
        byte[] bytes = new byte[16];
        for (int i = 0; i < 8; i++) {
            int g = groups.get(i);
            bytes[i * 2] = (byte) ((g >> 8) & 0xFF);
            bytes[i * 2 + 1] = (byte) (g & 0xFF);
        }
        return bytes;
    }

    private static String formatCanonical(byte[] bytes) {
        if (bytes.length == 4) {
            return (bytes[0] & 0xFF) + "." + (bytes[1] & 0xFF) + "." + (bytes[2] & 0xFF) + "." + (bytes[3] & 0xFF);
        }

        int[] groups = new int[8];
        for (int i = 0; i < 8; i++) {
            groups[i] = ((bytes[i * 2] & 0xFF) << 8) | (bytes[i * 2 + 1] & 0xFF);
        }

        // RFC 5952: compress longest run of consecutive zero hextets of length >= 2 (first on tie)
        int bestStart = -1;
        int bestLen = 0;
        int curStart = -1;
        int curLen = 0;
        for (int i = 0; i < 8; i++) {
            if (groups[i] == 0) {
                if (curStart == -1) {
                    curStart = i;
                    curLen = 1;
                } else {
                    curLen++;
                }
                if (curLen > bestLen) {
                    bestStart = curStart;
                    bestLen = curLen;
                }
            } else {
                curStart = -1;
                curLen = 0;
            }
        }
        if (bestLen < 2) {
            bestStart = -1;
            bestLen = 0;
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            if (i == bestStart) {
                sb.append("::");
                i += bestLen - 1;
                continue;
            }
            if (i > 0 && !(bestStart != -1 && i == bestStart + bestLen)) {
                sb.append(':');
            }
            sb.append(Integer.toHexString(groups[i]));
        }
        return sb.toString();
    }

    private record TrustedProxyMatcher(byte[] networkBytes, int prefixLength) {

        static TrustedProxyMatcher parse(String entry) {
            int slashIndex = entry.indexOf('/');
            if (slashIndex == -1) {
                byte[] ip = parseAndUnwrapIp(entry);
                if (ip == null) {
                    return null;
                }
                return new TrustedProxyMatcher(ip, ip.length * 8);
            }

            if (entry.indexOf('/', slashIndex + 1) != -1) {
                return null;
            }
            String addrPart = entry.substring(0, slashIndex).trim();
            String prefixPart = entry.substring(slashIndex + 1).trim();
            byte[] ip = parseAndUnwrapIp(addrPart);
            if (ip == null || prefixPart.isEmpty()) {
                return null;
            }
            int prefix;
            try {
                prefix = Integer.parseInt(prefixPart);
            } catch (NumberFormatException e) {
                return null;
            }
            int maxBits = ip.length * 8;
            if (prefix < 0 || prefix > maxBits) {
                return null;
            }
            return new TrustedProxyMatcher(mask(ip, prefix), prefix);
        }

        boolean matches(byte[] candidate) {
            if (candidate.length != networkBytes.length) {
                return false;
            }
            int fullBytes = prefixLength / 8;
            for (int i = 0; i < fullBytes; i++) {
                if (candidate[i] != networkBytes[i]) {
                    return false;
                }
            }
            int remainingBits = prefixLength % 8;
            if (remainingBits > 0) {
                int maskByte = 0xFF << (8 - remainingBits);
                return (candidate[fullBytes] & maskByte) == (networkBytes[fullBytes] & maskByte);
            }
            return true;
        }

        private static byte[] mask(byte[] bytes, int prefix) {
            byte[] masked = new byte[bytes.length];
            int fullBytes = prefix / 8;
            System.arraycopy(bytes, 0, masked, 0, fullBytes);
            int remainingBits = prefix % 8;
            if (remainingBits > 0) {
                int maskByte = 0xFF << (8 - remainingBits);
                masked[fullBytes] = (byte) (bytes[fullBytes] & maskByte);
            }
            return masked;
        }
    }
}
