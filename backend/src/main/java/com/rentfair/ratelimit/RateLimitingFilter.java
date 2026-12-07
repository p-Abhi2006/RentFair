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

        // If no rate-limiting tier applies, or if it is the comparison tier (handled at controller level), continue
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

    public RateLimitTier mapUriToTier(String uri) {
        if (uri == null) {
            return null;
        }

        // Tier 4: Health Check Probes (aggregate, liveness, and readiness endpoints)
        if (uri.equals("/api/health") || uri.startsWith("/api/health/")
                || uri.equals("/api/v1/health") || uri.startsWith("/api/v1/health/")
                || uri.equals("/health") || uri.startsWith("/health/")) {
            return RateLimitTier.HEALTH;
        }

        // Tier 1: Market Comparison (bypassed in filter for controller weighted handling)
        if (uri.startsWith("/api/v1/market-comparison") || uri.startsWith("/api/market-comparison")) {
            return RateLimitTier.COMPARISON;
        }

        // Tier 2: Rental Search & Market Baseline
        if (uri.equals("/api/rentals/search")
                || uri.equals("/api/v1/rentals")
                || uri.equals("/api/v1/rentals/")
                || uri.equals("/api/v1/market-baseline")
                || uri.equals("/api/market-baseline")) {
            return RateLimitTier.SEARCH;
        }

        // Tier 3: Database & Detail Lookups
        if (uri.startsWith("/api/v1/rentals/")) {
            return RateLimitTier.DATABASE;
        }

        // Tier 5: AI Financial Advisor (Diagnosis, Q&A & Advisor Stress-Test Alias)
        if (uri.startsWith("/api/v1/finance/advisor") || uri.startsWith("/api/finance/advisor")
                || uri.startsWith("/api/v2/finance/advisor")) {
            return RateLimitTier.AI_ADVISOR;
        }

        // Tier 6: Deterministic Finance Calculators (Budget, Affordability & Stress Test)
        if (matchesFinanceResource(uri, "budget")
                || matchesFinanceResource(uri, "affordability")
                || matchesFinanceResource(uri, "stress-test")) {
            return RateLimitTier.FINANCE;
        }

        return null;
    }

    private boolean matchesFinanceResource(String uri, String resource) {
        for (String prefix : List.of("/api/v1/finance/", "/api/v2/finance/", "/api/finance/")) {
            String base = prefix + resource;
            if (uri.equals(base) || uri.startsWith(base + "/")) {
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
