package com.rentfair.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import javax.sql.DataSource;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

@Configuration
public class DatabaseConfig {

    private static final Logger log = LoggerFactory.getLogger(DatabaseConfig.class);
    private static final String DEFAULT_H2_URL = "jdbc:h2:mem:rentfair;DB_CLOSE_DELAY=-1;MODE=PostgreSQL";
    private static final String H2_DRIVER = "org.h2.Driver";
    private static final String POSTGRES_DRIVER = "org.postgresql.Driver";

    @Value("${spring.datasource.url:${DATABASE_URL:}}")
    private String databaseUrl;

    @Value("${spring.datasource.username:${DATABASE_USERNAME:sa}}")
    private String defaultUsername;

    @Value("${spring.datasource.password:${DATABASE_PASSWORD:}}")
    private String defaultPassword;

    @Value("${spring.datasource.driver-class-name:${DATABASE_DRIVER:}}")
    private String defaultDriver;

    @Autowired
    public DatabaseConfig() {
    }

    DatabaseConfig(String databaseUrl, String defaultUsername, String defaultPassword, String defaultDriver) {
        this.databaseUrl = databaseUrl;
        this.defaultUsername = defaultUsername;
        this.defaultPassword = defaultPassword;
        this.defaultDriver = defaultDriver;
    }

    @Bean
    @Primary
    public DataSource dataSource() {
        return new HikariDataSource(buildHikariConfig());
    }

    HikariConfig buildHikariConfig() {
        String trimmedUrl = databaseUrl != null ? databaseUrl.trim() : "";

        if (trimmedUrl.isEmpty()) {
            log.info("Configured embedded H2 DataSource (default fallback)");
            HikariConfig config = createBaseConfig(DEFAULT_H2_URL, defaultUsername, defaultPassword, H2_DRIVER, false);
            return config;
        }

        String lowerUrl = trimmedUrl.toLowerCase(Locale.ROOT);
        if (lowerUrl.startsWith("postgres://") || lowerUrl.startsWith("postgresql://")) {
            return buildFromPostgresUri(trimmedUrl);
        }

        if (lowerUrl.startsWith("jdbc:postgresql:")) {
            String driver = resolvePostgresDriver(defaultDriver);
            log.info("Configured PostgreSQL DataSource via JDBC URL");
            return createBaseConfig(trimmedUrl, defaultUsername, defaultPassword, driver, true);
        }

        if (lowerUrl.startsWith("jdbc:")) {
            String driver = resolveGenericDriver(lowerUrl, defaultDriver);
            log.info("Configured DataSource via explicit JDBC URL");
            return createBaseConfig(trimmedUrl, defaultUsername, defaultPassword, driver, false);
        }

        log.error("Unsupported DATABASE_URL scheme configured; expected jdbc: or postgres(ql)://");
        throw new IllegalStateException("Unsupported database URL configuration.");
    }

    private HikariConfig buildFromPostgresUri(String rawUri) {
        URI uri;
        try {
            uri = new URI(rawUri);
        } catch (URISyntaxException e) {
            // Never log URISyntaxException.getMessage() or raw input because it echoes credentials.
            log.error("Invalid PostgreSQL DATABASE_URL URI syntax; verify host, port, and URL-encoded credentials.");
            throw new IllegalStateException("Invalid PostgreSQL DATABASE_URL configuration.");
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            log.error("Invalid PostgreSQL DATABASE_URL: missing host component.");
            throw new IllegalStateException("Invalid PostgreSQL DATABASE_URL configuration: missing host.");
        }

        int port = uri.getPort() == -1 ? 5432 : uri.getPort();
        String path = uri.getPath() != null ? uri.getPath() : "";
        String userInfo = uri.getUserInfo();
        String rawQuery = uri.getRawQuery() != null ? uri.getRawQuery() : uri.getQuery();
        String querySuffix = (rawQuery != null && !rawQuery.trim().isEmpty()) ? "?" + rawQuery.trim() : "";

        String username = defaultUsername;
        String password = defaultPassword;
        if (userInfo != null && !userInfo.isEmpty()) {
            int colonIdx = userInfo.indexOf(':');
            if (colonIdx >= 0) {
                username = userInfo.substring(0, colonIdx);
                password = userInfo.substring(colonIdx + 1);
            } else {
                username = userInfo;
            }
        }

        String jdbcUrl = String.format("jdbc:postgresql://%s:%d%s%s", host, port, path, querySuffix);
        String driver = resolvePostgresDriver(defaultDriver);

        // Log only host, port, and path; never log query string or credentials.
        log.info("Configured PostgreSQL DataSource for host '{}' port {} database '{}'",
                host, port, path.isEmpty() ? "<default>" : path);

        return createBaseConfig(jdbcUrl, username, password, driver, true);
    }

    private static String resolvePostgresDriver(String configuredDriver) {
        if (configuredDriver == null || configuredDriver.trim().isEmpty()
                || H2_DRIVER.equals(configuredDriver.trim())) {
            return POSTGRES_DRIVER;
        }
        return configuredDriver.trim();
    }

    private static String resolveGenericDriver(String lowerUrl, String configuredDriver) {
        if (configuredDriver != null && !configuredDriver.trim().isEmpty()) {
            return configuredDriver.trim();
        }
        if (lowerUrl.startsWith("jdbc:h2:")) {
            return H2_DRIVER;
        }
        return null;
    }

    private static HikariConfig createBaseConfig(String jdbcUrl,
                                                 String username,
                                                 String password,
                                                 String driverClassName,
                                                 boolean applyPostgresKeepalive) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(jdbcUrl);
        if (driverClassName != null && !driverClassName.isBlank()) {
            config.setDriverClassName(driverClassName);
        }
        config.setUsername(username);
        config.setPassword(password);
        config.setMaximumPoolSize(4);
        config.setMinimumIdle(1);
        config.setConnectionTimeout(3000);
        config.setValidationTimeout(1000);
        if (applyPostgresKeepalive) {
            config.setMaxLifetime(900000);
            config.setIdleTimeout(300000);
            config.setKeepaliveTime(120000);
        }
        return config;
    }
}
