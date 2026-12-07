package com.rentfair.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.rentfair.config.RateLimitProperties;
import com.rentfair.dto.ApiErrorResponse;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Servlet filter enforcing token-bucket rate limits on incoming API requests.
 * Tier 1 (Market Comparison) is bypassed here to allow weighted costing in the controller
 * after payload validation without consuming the request body inside the servlet filter.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class RateLimitingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitingFilter.class);

    private final RateLimitService rateLimitService;
    private final ClientIpResolver clientIpResolver;
    private final RateLimitProperties properties;
    private final ObjectMapper objectMapper;

    public RateLimitingFilter(RateLimitService rateLimitService, ClientIpResolver clientIpResolver) {
        this(rateLimitService, clientIpResolver, new RateLimitProperties(), new ObjectMapper().registerModule(new JavaTimeModule()));
    }

    @org.springframework.beans.factory.annotation.Autowired
    public RateLimitingFilter(RateLimitService rateLimitService,
                              ClientIpResolver clientIpResolver,
                              RateLimitProperties properties,
                              ObjectMapper objectMapper) {
        this.rateLimitService = rateLimitService;
        this.clientIpResolver = clientIpResolver;
        this.properties = properties;
        this.objectMapper = objectMapper != null
                ? objectMapper
                : new ObjectMapper().registerModule(new JavaTimeModule());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!properties.isEnabled()) {
            filterChain.doFilter(request, response);
            return;
        }

        // Allow CORS preflight requests through without consuming rate limit tokens
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String uri = request.getRequestURI();
        RateLimitTier tier = mapUriToTier(uri);

        // If no rate-limiting tier applies (non-API routes), or if it is the comparison tier (handled at controller level), continue
        if (tier == null || tier == RateLimitTier.COMPARISON) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = clientIpResolver.resolveClientIp(request);
        ConsumptionProbe probe = rateLimitService.tryConsume(tier, clientIp, 1);

        if (!probe.isConsumed()) {
            long retryAfterSeconds = Math.max(1, (long) Math.ceil(probe.getNanosToWaitForRefill() / 1_000_000_000.0));
            log.warn("Rate limit exceeded for tier '{}': IP={}, path={}, retryAfter={}s",
                    tier.getTierName(), clientIp, uri, retryAfterSeconds);

            sendRateLimitResponse(response, uri, tier, retryAfterSeconds);
            return;
        }

        filterChain.doFilter(request, response);
    }

    /**
     * Normalizes an incoming request URI by stripping query parameters, collapsing repeated slashes
     * and trailing slashes, and stripping per-segment matrix parameters ({@code ;...}) so path
     * variations cannot bypass rate limiting. Matrix-only segments (for example {@code /;x=1/})
     * are preserved as an explicit {@code ;} sentinel segment so malformed prefixes cannot vanish
     * or remap into privileged or exempt routes.
     */
    public String normalizeUri(String uri) {
        if (uri == null) {
            return null;
        }
        int queryIdx = uri.indexOf('?');
        String path = queryIdx >= 0 ? uri.substring(0, queryIdx) : uri;
        if (path.isEmpty()) {
            return "/";
        }

        String[] rawSegments = path.split("/");
        List<String> normalizedSegments = new java.util.ArrayList<>(rawSegments.length);
        for (String segment : rawSegments) {
            if (segment.isEmpty()) {
                continue;
            }
            // Strip raw or percent-encoded matrix parameters (;param=val or %3Bparam=val)
            String decodedSemicolon = segment.replace("%3B", ";").replace("%3b", ";");
            int semiIdx = decodedSemicolon.indexOf(';');
            String cleanSegment = semiIdx >= 0 ? decodedSemicolon.substring(0, semiIdx) : decodedSemicolon;
            normalizedSegments.add(cleanSegment.isEmpty() ? ";" : cleanSegment);
        }

        if (normalizedSegments.isEmpty()) {
            return "/";
        }
        return "/" + String.join("/", normalizedSegments);
    }

    /**
     * Maps normalized request URIs to their designated RateLimitTier.
     * Unmatched {@code /api/**} routes (including malformed prefix variations such as
     * {@code /;x=1/api/...}) fail closed to {@link RateLimitTier#DATABASE}.
     */
    public RateLimitTier mapUriToTier(String uri) {
        if (uri == null) {
            return null;
        }

        String normalized = normalizeUri(uri);

        // Tier 4: Health Check Probes (aggregate, liveness, and readiness endpoints)
        if (matchesPathOrSubtree(normalized, "/api/health")
                || matchesPathOrSubtree(normalized, "/api/v1/health")
                || matchesPathOrSubtree(normalized, "/health")) {
            return RateLimitTier.HEALTH;
        }

        // Tier 1: Market Comparison (bypassed in filter for controller weighted handling)
        if (matchesPathOrSubtree(normalized, "/api/v1/market-comparison")
                || matchesPathOrSubtree(normalized, "/api/market-comparison")) {
            return RateLimitTier.COMPARISON;
        }

        // Tier 2: Rental Search & Market Baseline
        if (normalized.equals("/api/rentals/search")
                || normalized.equals("/api/v1/rentals")
                || normalized.equals("/api/v1/market-baseline")
                || normalized.equals("/api/market-baseline")) {
            return RateLimitTier.SEARCH;
        }

        // Tier 3: Database & Detail Lookups
        if (normalized.startsWith("/api/v1/rentals/")) {
            return RateLimitTier.DATABASE;
        }

        // Tier 5: AI Financial Advisor (Diagnosis, Q&A & Advisor Stress-Test Alias)
        if (matchesPathOrSubtree(normalized, "/api/v1/finance/advisor")
                || matchesPathOrSubtree(normalized, "/api/finance/advisor")
                || matchesPathOrSubtree(normalized, "/api/v2/finance/advisor")) {
            return RateLimitTier.AI_ADVISOR;
        }

        // Tier 6: Deterministic Finance Calculators (Budget, Affordability & Stress Test)
        if (matchesFinanceResource(normalized, "budget")
                || matchesFinanceResource(normalized, "affordability")
                || matchesFinanceResource(normalized, "stress-test")) {
            return RateLimitTier.FINANCE;
        }

        // Fail closed for any other /api/** endpoint or leading matrix-prefixed /;/api/** path
        // so unknown or malformed routes cannot bypass rate limiting or gain privileged tiers.
        if (targetsApiNamespace(normalized)) {
            return RateLimitTier.DATABASE;
        }

        return null;
    }

    private boolean targetsApiNamespace(String normalized) {
        String candidate = normalized;
        while (candidate.startsWith("/;/")) {
            candidate = candidate.substring(2);
        }
        return candidate.equals("/api") || candidate.startsWith("/api/");
    }

    private boolean matchesPathOrSubtree(String normalizedUri, String basePath) {
        return normalizedUri.equals(basePath) || normalizedUri.startsWith(basePath + "/");
    }

    private boolean matchesFinanceResource(String normalizedUri, String resource) {
        for (String prefix : List.of("/api/v1/finance/", "/api/v2/finance/", "/api/finance/")) {
            String base = prefix + resource;
            if (matchesPathOrSubtree(normalizedUri, base)) {
                return true;
            }
        }
        return false;
    }

    private void sendRateLimitResponse(HttpServletResponse response,
                                       String uri,
                                       RateLimitTier tier,
                                       long retryAfterSeconds) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));

        ApiErrorResponse error = new ApiErrorResponse(
                HttpStatus.TOO_MANY_REQUESTS.value(),
                "RATE_LIMIT_EXCEEDED",
                "Rate limit exceeded for " + tier.getTierName() + ". Please retry later.",
                uri,
                List.of("Retry after " + retryAfterSeconds + " seconds")
        );

        response.getOutputStream().write(objectMapper.writeValueAsBytes(error));
    }
}
