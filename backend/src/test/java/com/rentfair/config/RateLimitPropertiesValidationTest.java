package com.rentfair.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNoException;

class RateLimitPropertiesValidationTest {

    @Test
    @DisplayName("Default properties pass startup validation")
    void defaultPropertiesPassValidation() {
        RateLimitProperties props = new RateLimitProperties();
        assertThatNoException().isThrownBy(props::validate);
    }

    @Test
    @DisplayName("Zero or negative cacheMaxSize throws IllegalStateException on startup")
    void invalidCacheMaxSizeThrowsException() {
        RateLimitProperties props = new RateLimitProperties();
        props.setCacheMaxSize(0);
        assertThatIllegalStateException()
                .isThrownBy(props::validate)
                .withMessageContaining("cache-max-size must be greater than 0");
    }

    @Test
    @DisplayName("Zero or negative tier capacity throws IllegalStateException on startup")
    void invalidTierCapacityThrowsException() {
        RateLimitProperties props = new RateLimitProperties();
        props.getTiers().getSearch().setCapacity(-5);
        assertThatIllegalStateException()
                .isThrownBy(props::validate)
                .withMessageContaining("capacity must be greater than 0");
    }

    @Test
    @DisplayName("Zero or negative finance tier refillTokens throws IllegalStateException on startup")
    void invalidFinanceTierRefillThrowsException() {
        RateLimitProperties props = new RateLimitProperties();
        props.getTiers().getFinance().setRefillTokens(0);
        assertThatIllegalStateException()
                .isThrownBy(props::validate)
                .withMessageContaining("Tier 'finance' refillTokens must be greater than 0");
    }

    @Test
    @DisplayName("SerpApi zero or negative outbound capacity throws IllegalStateException on startup")
    void invalidSerpApiOutboundCapacityThrowsException() {
        SerpApiProperties props = new SerpApiProperties();
        props.setOutboundRateLimitCapacity(0);
        assertThatIllegalStateException()
                .isThrownBy(props::validate)
                .withMessageContaining("serpapi.outbound-rate-limit-capacity must be greater than 0");
    }

    @Test
    @DisplayName("SerpApi zero or negative timeout throws IllegalStateException on startup")
    void invalidSerpApiTimeoutThrowsException() {
        SerpApiProperties props = new SerpApiProperties();
        props.setTimeoutSeconds(-1);
        assertThatIllegalStateException()
                .isThrownBy(props::validate)
                .withMessageContaining("serpapi.timeout-seconds must be greater than 0");
    }
}
