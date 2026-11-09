package com.rentfair.controller;

import com.rentfair.config.SerpApiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
public class HealthController {

    private static final Logger log = LoggerFactory.getLogger(HealthController.class);

    private final SerpApiProperties serpApiProperties;
    private final DataSource dataSource;
    private final Instant startTime = Instant.now();

    public HealthController(SerpApiProperties serpApiProperties, DataSource dataSource) {
        this.serpApiProperties = serpApiProperties;
        this.dataSource = dataSource;
    }

    /**
     * Lightweight Liveness Probe.
     * Zero external dependencies. Never touches PostgreSQL, SerpApi, or any third-party service.
     * Confirms only that Tomcat and the Spring ApplicationContext are running and accepting HTTP requests.
     */
    @GetMapping({"/api/health/liveness", "/api/v1/health/liveness", "/health/liveness"})
    public ResponseEntity<Map<String, Object>> liveness() {
        Map<String, Object> liveness = new LinkedHashMap<>();
        liveness.put("status", "UP");
        liveness.put("timestamp", Instant.now().toString());
        liveness.put("uptimeSeconds", Duration.between(startTime, Instant.now()).getSeconds());
        return ResponseEntity.ok(liveness);
    }

    /**
     * Dependency Readiness Probe.
     * Validates PostgreSQL connectivity with bounded timeout.
     * Returns HTTP 200 when ready to serve database-backed traffic; returns HTTP 503 when connectivity fails.
     * Sanitizes errors to prevent exposing internal infrastructure details.
     */
    @GetMapping({"/api/health/readiness", "/api/v1/health/readiness", "/health/readiness"})
    public ResponseEntity<Map<String, Object>> readiness() {
        Map<String, Object> readiness = new LinkedHashMap<>();
        Map<String, Object> dbStatus = new LinkedHashMap<>();

        try (Connection conn = dataSource.getConnection()) {
            dbStatus.put("status", "UP");
            dbStatus.put("databaseProduct", conn.getMetaData().getDatabaseProductName());
            readiness.put("status", "UP");
            readiness.put("database", dbStatus);
            return ResponseEntity.ok(readiness);
        } catch (Exception e) {
            log.warn("Readiness probe database check failed: {}", e.getMessage());
            dbStatus.put("status", "DOWN");
            dbStatus.put("error", "Database connectivity unavailable");
            readiness.put("status", "DOWN");
            readiness.put("database", dbStatus);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(readiness);
        }
    }

    /**
     * Comprehensive Health Endpoint (Backward-Compatible).
     * Preserves existing contract for existing dashboards or external monitoring.
     */
    @GetMapping({"/api/health", "/api/v1/health", "/health"})
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> health = new LinkedHashMap<>();
        health.put("status", "UP");
        health.put("service", "RentFair — Rental Price Fairness Intelligence Platform");
        health.put("version", "0.1.0");
        health.put("timestamp", Instant.now().toString());
        health.put("uptimeSeconds", Duration.between(startTime, Instant.now()).getSeconds());

        // SerpApi configuration status (safe disclosure - never leaks API key value)
        String key = serpApiProperties.getApiKey();
        boolean keyConfigured = key != null && !key.trim().isEmpty() && !"your_serpapi_api_key_here".equals(key);
        Map<String, Object> serpApiStatus = new LinkedHashMap<>();
        serpApiStatus.put("configured", keyConfigured);
        serpApiStatus.put("engine", serpApiProperties.getEngine());
        serpApiStatus.put("timeoutSeconds", serpApiProperties.getTimeoutSeconds());
        health.put("serpApi", serpApiStatus);

        // Database status
        Map<String, Object> dbStatus = new LinkedHashMap<>();
        try (Connection conn = dataSource.getConnection()) {
            dbStatus.put("status", "UP");
            dbStatus.put("databaseProduct", conn.getMetaData().getDatabaseProductName());
        } catch (Exception e) {
            dbStatus.put("status", "DOWN");
            dbStatus.put("error", "Database connectivity unavailable");
        }
        health.put("database", dbStatus);

        return ResponseEntity.ok(health);
    }
}
