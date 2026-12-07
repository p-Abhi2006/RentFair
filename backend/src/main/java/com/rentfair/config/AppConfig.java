package com.rentfair.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;

@Configuration
public class AppConfig {

    public static final String RENTAL_SEARCHES_CACHE = "rentalSearches";
    public static final String MARKET_BASELINES_CACHE = "marketBaselines";

    @Value("${cors.allowed-origins:http://localhost:3000,http://localhost:3001,http://localhost:5173,http://localhost:4173}")
    private String allowedOrigins;

    @Value("${rentfair.cache.rental-searches.max-size:200}")
    private long rentalSearchesMaxSize = 200L;

    @Value("${rentfair.cache.rental-searches.expire-minutes:15}")
    private long rentalSearchesExpireMinutes = 15L;

    @Value("${rentfair.cache.market-baselines.max-size:200}")
    private long marketBaselinesMaxSize = 200L;

    @Value("${rentfair.cache.market-baselines.expire-minutes:30}")
    private long marketBaselinesExpireMinutes = 30L;

    public SimpleClientHttpRequestFactory createRequestFactory(SerpApiProperties serpApiProperties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        int timeoutSeconds = serpApiProperties != null && serpApiProperties.getTimeoutSeconds() > 0
                ? serpApiProperties.getTimeoutSeconds()
                : 15;
        requestFactory.setConnectTimeout(Duration.ofSeconds(timeoutSeconds));
        requestFactory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        return requestFactory;
    }

    @Bean
    public RestClient restClient(SerpApiProperties serpApiProperties) {
        return RestClient.builder()
                .baseUrl(serpApiProperties.getBaseUrl())
                .requestFactory(createRequestFactory(serpApiProperties))
                .build();
    }

    @Bean
    public RestTemplate restTemplate(SerpApiProperties serpApiProperties) {
        int timeoutSeconds = serpApiProperties != null && serpApiProperties.getTimeoutSeconds() > 0
                ? serpApiProperties.getTimeoutSeconds()
                : 15;
        return new RestTemplateBuilder()
                .setConnectTimeout(Duration.ofSeconds(timeoutSeconds))
                .setReadTimeout(Duration.ofSeconds(timeoutSeconds))
                .build();
    }

    @Bean
    public CacheManager cacheManager() {
        return buildCacheManager(
                rentalSearchesMaxSize,
                rentalSearchesExpireMinutes,
                marketBaselinesMaxSize,
                marketBaselinesExpireMinutes,
                Ticker.systemTicker()
        );
    }

    /**
     * Builds bounded Caffeine caches with explicit size limits and write-expiration TTLs.
     */
    CacheManager buildCacheManager(long rentalMaxSize,
                                   long rentalExpireMinutes,
                                   long baselineMaxSize,
                                   long baselineExpireMinutes,
                                   Ticker ticker) {
        if (rentalMaxSize <= 0 || rentalExpireMinutes <= 0
                || baselineMaxSize <= 0 || baselineExpireMinutes <= 0) {
            throw new IllegalStateException("Cache max-size and expire-minutes must be strictly positive.");
        }

        Ticker effectiveTicker = ticker != null ? ticker : Ticker.systemTicker();

        CaffeineCache rentalSearchesCache = new CaffeineCache(
                RENTAL_SEARCHES_CACHE,
                Caffeine.newBuilder()
                        .maximumSize(rentalMaxSize)
                        .expireAfterWrite(Duration.ofMinutes(rentalExpireMinutes))
                        .ticker(effectiveTicker)
                        .recordStats()
                        .build()
        );

        CaffeineCache marketBaselinesCache = new CaffeineCache(
                MARKET_BASELINES_CACHE,
                Caffeine.newBuilder()
                        .maximumSize(baselineMaxSize)
                        .expireAfterWrite(Duration.ofMinutes(baselineExpireMinutes))
                        .ticker(effectiveTicker)
                        .recordStats()
                        .build()
        );

        SimpleCacheManager manager = new SimpleCacheManager();
        manager.setCaches(List.of(rentalSearchesCache, marketBaselinesCache));
        manager.initializeCaches();
        return manager;
    }

    @Bean
    public FilterRegistrationBean<CorsFilter> corsFilterRegistration() {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", buildCorsConfiguration(allowedOrigins));
        FilterRegistrationBean<CorsFilter> registration = new FilterRegistrationBean<>(new CorsFilter(source));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        registration.addUrlPatterns("/*");
        return registration;
    }

    /**
     * Builds the CORS configuration from a comma-separated origin list.
     * Wildcard origins ("*") never enable credentials to prevent unsafe wildcard credentialed CORS.
     * Exposes {@code Retry-After} so browser fetch clients can inspect rate-limit backoff headers.
     */
    public CorsConfiguration buildCorsConfiguration(String rawAllowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        String sourceOrigins = rawAllowedOrigins != null ? rawAllowedOrigins : "";

        List<String> origins = Arrays.stream(sourceOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();

        boolean containsWildcard = origins.stream().anyMatch("*"::equals);
        config.setAllowCredentials(!containsWildcard && !origins.isEmpty());
        config.setAllowedOriginPatterns(origins);
        config.addAllowedHeader("*");
        config.addAllowedMethod("*");
        config.setExposedHeaders(List.of(HttpHeaders.RETRY_AFTER));
        return config;
    }
}
