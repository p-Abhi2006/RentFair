package com.rentfair.config;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.zaxxer.hikari.HikariConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DatabaseConfigTest {

    @Test
    @DisplayName("Parses postgres:// URI without logging password or query parameters")
    void parsesPostgresUriWithoutLeakingSecretsInLogs() {
        Logger logger = (Logger) LoggerFactory.getLogger(DatabaseConfig.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            DatabaseConfig configBean = new DatabaseConfig(
                    "postgresql://rentuser:SuperSecretPass99@db.render.internal:5433/rentfair?sslmode=require&token=SecretToken123",
                    "sa",
                    "",
                    "org.h2.Driver"
            );

            HikariConfig hikari = configBean.buildHikariConfig();
            assertThat(hikari.getJdbcUrl()).isEqualTo("jdbc:postgresql://db.render.internal:5433/rentfair?sslmode=require&token=SecretToken123");
            assertThat(hikari.getUsername()).isEqualTo("rentuser");
            assertThat(hikari.getPassword()).isEqualTo("SuperSecretPass99");
            assertThat(hikari.getDriverClassName()).isEqualTo("org.postgresql.Driver");

            String allLogs = appender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .reduce("", (a, b) -> a + "\n" + b);

            assertThat(allLogs).contains("db.render.internal");
            assertThat(allLogs).doesNotContain("SuperSecretPass99");
            assertThat(allLogs).doesNotContain("SecretToken123");
            assertThat(allLogs).doesNotContain("sslmode=require");
            assertThat(allLogs).doesNotContain("rentuser");
        } finally {
            logger.detachAppender(appender);
        }
    }

    @Test
    @DisplayName("Invalid postgres:// URI fails fast with sanitized exception and sanitized logs")
    void invalidPostgresUriFailsFastWithSanitizedError() {
        Logger logger = (Logger) LoggerFactory.getLogger(DatabaseConfig.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            DatabaseConfig configBean = new DatabaseConfig(
                    "postgres://secretUser:RawSecretWithBadChar[1]@db.example.com:5432/rentfair",
                    "sa",
                    "",
                    "org.h2.Driver"
            );

            assertThatThrownBy(configBean::buildHikariConfig)
                    .isInstanceOf(IllegalStateException.class)
                    .satisfies(ex -> {
                        assertThat(ex.getMessage()).doesNotContain("secretUser");
                        assertThat(ex.getMessage()).doesNotContain("RawSecretWithBadChar");
                        assertThat(ex.getMessage()).doesNotContain("db.example.com");
                    });

            String allLogs = appender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .reduce("", (a, b) -> a + "\n" + b);

            assertThat(allLogs).doesNotContain("secretUser");
            assertThat(allLogs).doesNotContain("RawSecretWithBadChar");
            assertThat(allLogs).doesNotContain("db.example.com");
        } finally {
            logger.detachAppender(appender);
        }
    }

    @Test
    @DisplayName("postgres:// URI missing host fails fast")
    void postgresUriMissingHostFailsFast() {
        DatabaseConfig configBean = new DatabaseConfig(
                "postgres:///rentfair",
                "sa",
                "",
                ""
        );

        assertThatThrownBy(configBean::buildHikariConfig)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("missing host");
    }

    @Test
    @DisplayName("Infers PostgreSQL driver for jdbc:postgresql URLs when default driver is H2 or blank")
    void infersPostgresDriverWhenDefaultIsH2OrBlank() {
        DatabaseConfig withH2Default = new DatabaseConfig(
                "jdbc:postgresql://localhost:5432/rentfair",
                "pguser",
                "pgpass",
                "org.h2.Driver"
        );
        assertThat(withH2Default.buildHikariConfig().getDriverClassName()).isEqualTo("org.postgresql.Driver");

        DatabaseConfig withBlankDriver = new DatabaseConfig(
                "jdbc:postgresql://localhost:5432/rentfair",
                "pguser",
                "pgpass",
                ""
        );
        assertThat(withBlankDriver.buildHikariConfig().getDriverClassName()).isEqualTo("org.postgresql.Driver");
    }

    @Test
    @DisplayName("Preserves explicit non-H2 driver override and embedded H2 fallback")
    void preservesExplicitDriverOverrideAndH2Fallback() {
        DatabaseConfig explicitOverride = new DatabaseConfig(
                "jdbc:h2:mem:customdb;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
                "sa",
                "",
                "org.h2.Driver"
        );
        HikariConfig explicitConfig = explicitOverride.buildHikariConfig();
        assertThat(explicitConfig.getJdbcUrl()).isEqualTo("jdbc:h2:mem:customdb;DB_CLOSE_DELAY=-1;MODE=PostgreSQL");
        assertThat(explicitConfig.getDriverClassName()).isEqualTo("org.h2.Driver");

        DatabaseConfig fallback = new DatabaseConfig("", "sa", "", "");
        HikariConfig fallbackConfig = fallback.buildHikariConfig();
        assertThat(fallbackConfig.getJdbcUrl()).isEqualTo("jdbc:h2:mem:rentfair;DB_CLOSE_DELAY=-1;MODE=PostgreSQL");
        assertThat(fallbackConfig.getDriverClassName()).isEqualTo("org.h2.Driver");
    }

    @Test
    @DisplayName("Unsupported non-JDBC URL scheme fails fast without creating a bad pool")
    void unsupportedUrlSchemeFailsFast() {
        DatabaseConfig configBean = new DatabaseConfig("mysql://user:pass@localhost:3306/db", "u", "p", "");
        assertThatThrownBy(configBean::buildHikariConfig)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Unsupported database URL");
    }
}
