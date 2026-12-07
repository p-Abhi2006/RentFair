package com.rentfair.config;

import com.rentfair.ratelimit.RateLimitTier;
import jakarta.annotation.PostConstruct;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.List;

@Configuration
@ConfigurationProperties(prefix = "rentfair.rate-limit")
@Validated
public class RateLimitProperties {

    private boolean enabled = true;
    private List<String> trustedProxies = new ArrayList<>();

    @Min(value = 1, message = "cacheMaxSize must be greater than 0")
    private long cacheMaxSize = 10000;

    @Min(value = 1, message = "cacheExpireMinutes must be greater than 0")
    private long cacheExpireMinutes = 10;

    @Valid
    @NotNull(message = "tiers must not be null")
    private Tiers tiers = new Tiers();

    @PostConstruct
    public void validate() {
        if (cacheMaxSize <= 0) {
            throw new IllegalStateException("rentfair.rate-limit.cache-max-size must be greater than 0. Found: " + cacheMaxSize);
        }
        if (cacheExpireMinutes <= 0) {
            throw new IllegalStateException("rentfair.rate-limit.cache-expire-minutes must be greater than 0. Found: " + cacheExpireMinutes);
        }
        if (tiers != null) {
            validateTier("comparison", tiers.getComparison());
            validateTier("search", tiers.getSearch());
            validateTier("database", tiers.getDatabase());
            validateTier("health", tiers.getHealth());
            validateTier("aiAdvisor", tiers.getAiAdvisor());
            validateTier("finance", tiers.getFinance());
        }
    }

    private void validateTier(String name, TierConfig tier) {
        if (tier == null) {
            throw new IllegalStateException("Tier configuration for '" + name + "' must not be null.");
        }
        if (tier.getCapacity() <= 0) {
            throw new IllegalStateException("Tier '" + name + "' capacity must be greater than 0. Found: " + tier.getCapacity());
        }
        if (tier.getRefillTokens() <= 0) {
            throw new IllegalStateException("Tier '" + name + "' refillTokens must be greater than 0. Found: " + tier.getRefillTokens());
        }
        if (tier.getRefillDurationSeconds() <= 0) {
            throw new IllegalStateException("Tier '" + name + "' refillDurationSeconds must be greater than 0. Found: " + tier.getRefillDurationSeconds());
        }
    }

    public static class Tiers {
        @Valid
        @NotNull
        private TierConfig comparison = new TierConfig(10, 4, 60);

        @Valid
        @NotNull
        private TierConfig search = new TierConfig(15, 10, 60);

        @Valid
        @NotNull
        private TierConfig database = new TierConfig(40, 30, 60);

        @Valid
        @NotNull
        private TierConfig health = new TierConfig(60, 60, 60);

        @Valid
        @NotNull
        private TierConfig aiAdvisor = new TierConfig(10, 10, 60);

        @Valid
        @NotNull
        private TierConfig finance = new TierConfig(30, 20, 60);

        public TierConfig getComparison() {
            return comparison;
        }

        public void setComparison(TierConfig comparison) {
            this.comparison = comparison;
        }

        public TierConfig getSearch() {
            return search;
        }

        public void setSearch(TierConfig search) {
            this.search = search;
        }

        public TierConfig getDatabase() {
            return database;
        }

        public void setDatabase(TierConfig database) {
            this.database = database;
        }

        public TierConfig getHealth() {
            return health;
        }

        public void setHealth(TierConfig health) {
            this.health = health;
        }

        public TierConfig getAiAdvisor() {
            return aiAdvisor;
        }

        public void setAiAdvisor(TierConfig aiAdvisor) {
            this.aiAdvisor = aiAdvisor;
        }

        public TierConfig getFinance() {
            return finance;
        }

        public void setFinance(TierConfig finance) {
            this.finance = finance;
        }
    }

    public static class TierConfig {
        @Min(value = 1, message = "capacity must be greater than 0")
        private long capacity;

        @Min(value = 1, message = "refillTokens must be greater than 0")
        private long refillTokens;

        @Min(value = 1, message = "refillDurationSeconds must be greater than 0")
        private long refillDurationSeconds;

        public TierConfig() {
        }

        public TierConfig(long capacity, long refillTokens, long refillDurationSeconds) {
            this.capacity = capacity;
            this.refillTokens = refillTokens;
            this.refillDurationSeconds = refillDurationSeconds;
        }

        public long getCapacity() {
            return capacity;
        }

        public void setCapacity(long capacity) {
            this.capacity = capacity;
        }

        public long getRefillTokens() {
            return refillTokens;
        }

        public void setRefillTokens(long refillTokens) {
            this.refillTokens = refillTokens;
        }

        public long getRefillDurationSeconds() {
            return refillDurationSeconds;
        }

        public void setRefillDurationSeconds(long refillDurationSeconds) {
            this.refillDurationSeconds = refillDurationSeconds;
        }
    }

    public TierConfig getTierConfig(RateLimitTier tier) {
        if (tiers == null) {
            return new TierConfig(10, 10, 60);
        }
        return switch (tier) {
            case COMPARISON -> tiers.getComparison();
            case SEARCH -> tiers.getSearch();
            case DATABASE -> tiers.getDatabase();
            case HEALTH -> tiers.getHealth();
            case AI_ADVISOR -> tiers.getAiAdvisor();
            case FINANCE -> tiers.getFinance();
        };
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public List<String> getTrustedProxies() {
        return trustedProxies;
    }

    public void setTrustedProxies(List<String> trustedProxies) {
        this.trustedProxies = trustedProxies;
    }

    public long getCacheMaxSize() {
        return cacheMaxSize;
    }

    public void setCacheMaxSize(long cacheMaxSize) {
        this.cacheMaxSize = cacheMaxSize;
    }

    public long getCacheExpireMinutes() {
        return cacheExpireMinutes;
    }

    public void setCacheExpireMinutes(long cacheExpireMinutes) {
        this.cacheExpireMinutes = cacheExpireMinutes;
    }

    public Tiers getTiers() {
        return tiers;
    }

    public void setTiers(Tiers tiers) {
        this.tiers = tiers;
    }
}
