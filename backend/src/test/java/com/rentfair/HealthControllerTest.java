package com.rentfair;

import com.rentfair.config.SerpApiProperties;
import com.rentfair.controller.HealthController;
import com.rentfair.ratelimit.ClientIpResolver;
import com.rentfair.ratelimit.RateLimitService;
import com.rentfair.ratelimit.RateLimitTier;
import com.rentfair.ratelimit.RateLimitingFilter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HealthControllerTest {

    @Test
    @DisplayName("Liveness probe returns HTTP 200 UP and never invokes DataSource.getConnection()")
    void testLivenessProbeReturnsUpAndDoesNotAccessDatabase() throws Exception {
        SerpApiProperties properties = new SerpApiProperties();
        DataSource mockDataSource = mock(DataSource.class);

        HealthController controller = new HealthController(properties, mockDataSource);
        ResponseEntity<Map<String, Object>> response = controller.liveness();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        Map<String, Object> body = response.getBody();
        assertNotNull(body);
        assertEquals("UP", body.get("status"));
        assertNotNull(body.get("timestamp"));
        assertNotNull(body.get("uptimeSeconds"));

        // Strictly verify that the database was never touched
        verify(mockDataSource, never()).getConnection();
    }

    @Test
    @DisplayName("Readiness probe returns HTTP 200 UP when database connection succeeds")
    void testReadinessProbeReturnsUpWhenDatabaseAvailable() throws Exception {
        SerpApiProperties properties = new SerpApiProperties();
        DataSource mockDataSource = mock(DataSource.class);
        Connection mockConnection = mock(Connection.class);
        DatabaseMetaData mockMetaData = mock(DatabaseMetaData.class);

        when(mockDataSource.getConnection()).thenReturn(mockConnection);
        when(mockConnection.getMetaData()).thenReturn(mockMetaData);
        when(mockMetaData.getDatabaseProductName()).thenReturn("PostgreSQL");

        HealthController controller = new HealthController(properties, mockDataSource);
        ResponseEntity<Map<String, Object>> response = controller.readiness();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        Map<String, Object> body = response.getBody();
        assertNotNull(body);
        assertEquals("UP", body.get("status"));
        @SuppressWarnings("unchecked")
        Map<String, Object> db = (Map<String, Object>) body.get("database");
        assertNotNull(db);
        assertEquals("UP", db.get("status"));
        assertEquals("PostgreSQL", db.get("databaseProduct"));

        // Verify try-with-resources closed the connection
        verify(mockConnection, times(1)).close();
    }

    @Test
    @DisplayName("Readiness probe returns HTTP 503 SERVICE_UNAVAILABLE when database connection fails")
    void testReadinessProbeReturns503WhenDatabaseFails() throws Exception {
        SerpApiProperties properties = new SerpApiProperties();
        DataSource mockDataSource = mock(DataSource.class);

        when(mockDataSource.getConnection()).thenThrow(new SQLException("Connection timed out after 3000ms"));

        HealthController controller = new HealthController(properties, mockDataSource);
        ResponseEntity<Map<String, Object>> response = controller.readiness();

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        Map<String, Object> body = response.getBody();
        assertNotNull(body);
        assertEquals("DOWN", body.get("status"));

        @SuppressWarnings("unchecked")
        Map<String, Object> db = (Map<String, Object>) body.get("database");
        assertNotNull(db);
        assertEquals("DOWN", db.get("status"));
        assertEquals("Database connectivity unavailable", db.get("error"));

        // Assert sensitive exception details are not exposed to clients
        assertFalse(db.get("error").toString().contains("timed out"));
    }

    @Test
    @DisplayName("Legacy /health endpoint preserves backward compatibility and returns HTTP 200")
    void testHealthEndpointReturnsUpStatus() throws Exception {
        SerpApiProperties properties = new SerpApiProperties();
        properties.setApiKey("test-key");
        properties.setEngine("google");
        properties.setTimeoutSeconds(15);

        DataSource mockDataSource = mock(DataSource.class);
        Connection mockConnection = mock(Connection.class);
        DatabaseMetaData mockMetaData = mock(DatabaseMetaData.class);

        when(mockDataSource.getConnection()).thenReturn(mockConnection);
        when(mockConnection.getMetaData()).thenReturn(mockMetaData);
        when(mockMetaData.getDatabaseProductName()).thenReturn("H2");

        HealthController controller = new HealthController(properties, mockDataSource);
        ResponseEntity<Map<String, Object>> response = controller.health();

        assertEquals(200, response.getStatusCode().value());
        Map<String, Object> body = response.getBody();
        assertNotNull(body);
        assertEquals("UP", body.get("status"));
        assertEquals("0.1.0", body.get("version"));

        @SuppressWarnings("unchecked")
        Map<String, Object> serpApi = (Map<String, Object>) body.get("serpApi");
        assertNotNull(serpApi);
        assertEquals(true, serpApi.get("configured"));

        @SuppressWarnings("unchecked")
        Map<String, Object> db = (Map<String, Object>) body.get("database");
        assertNotNull(db);
        assertEquals("UP", db.get("status"));
        assertEquals("H2", db.get("databaseProduct"));

        verify(mockConnection, times(1)).close();
    }

    @Test
    @DisplayName("Legacy /health endpoint catches database exceptions, sanitizes error, and returns HTTP 200")
    void testHealthEndpointSanitizesDatabaseError() throws Exception {
        SerpApiProperties properties = new SerpApiProperties();
        DataSource mockDataSource = mock(DataSource.class);

        when(mockDataSource.getConnection()).thenThrow(new SQLException("Secret db password connection refused"));

        HealthController controller = new HealthController(properties, mockDataSource);
        ResponseEntity<Map<String, Object>> response = controller.health();

        assertEquals(200, response.getStatusCode().value());
        Map<String, Object> body = response.getBody();
        assertNotNull(body);
        assertEquals("UP", body.get("status"));

        @SuppressWarnings("unchecked")
        Map<String, Object> db = (Map<String, Object>) body.get("database");
        assertNotNull(db);
        assertEquals("DOWN", db.get("status"));
        assertEquals("Database connectivity unavailable", db.get("error"));
        assertFalse(db.get("error").toString().contains("Secret"));
    }

    @Test
    @DisplayName("All health check paths are mapped to RateLimitTier.HEALTH in RateLimitingFilter")
    void testAllHealthPathsMappedToHealthTier() {
        RateLimitingFilter filter = new RateLimitingFilter(mock(RateLimitService.class), mock(ClientIpResolver.class));
        String[] healthUris = {
                "/api/health",
                "/api/v1/health",
                "/health",
                "/api/health/liveness",
                "/api/v1/health/liveness",
                "/health/liveness",
                "/api/health/readiness",
                "/api/v1/health/readiness",
                "/health/readiness"
        };

        for (String uri : healthUris) {
            assertEquals(RateLimitTier.HEALTH, filter.mapUriToTier(uri),
                    "URI " + uri + " must be mapped to RateLimitTier.HEALTH");
        }
    }
}
