package com.rentfair.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.web.cors.CorsConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

class AppConfigCorsTest {

    private final AppConfig appConfig = new AppConfig();

    @Test
    @DisplayName("Explicit origins preserve credentials support and expose Retry-After header")
    void explicitOriginsAllowCredentials() {
        CorsConfiguration config = appConfig.buildCorsConfiguration("http://localhost:3000, https://rentfair.example.com");

        assertThat(config.getAllowCredentials()).isTrue();
        assertThat(config.getAllowedOriginPatterns())
                .containsExactly("http://localhost:3000", "https://rentfair.example.com");
        assertThat(config.getExposedHeaders()).containsExactly(HttpHeaders.RETRY_AFTER);
    }

    @Test
    @DisplayName("Wildcard origin disables allowCredentials to prevent unsafe wildcard credentialed CORS")
    void wildcardOriginDisablesCredentials() {
        CorsConfiguration config = appConfig.buildCorsConfiguration("*");

        assertThat(config.getAllowCredentials()).isFalse();
        assertThat(config.getAllowedOriginPatterns()).containsExactly("*");
    }

    @Test
    @DisplayName("Empty or blank origins list disables credentials")
    void emptyOriginsDisablesCredentials() {
        CorsConfiguration config = appConfig.buildCorsConfiguration("   ");

        assertThat(config.getAllowCredentials()).isFalse();
        assertThat(config.getAllowedOriginPatterns()).isEmpty();
    }
}
