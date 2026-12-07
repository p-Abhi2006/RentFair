package com.rentfair.ratelimit;

public enum RateLimitTier {
    COMPARISON("comparison"),
    SEARCH("search"),
    DATABASE("database"),
    HEALTH("health"),
    AI_ADVISOR("ai-advisor"),
    FINANCE("finance");

    private final String tierName;

    RateLimitTier(String tierName) {
        this.tierName = tierName;
    }

    public String getTierName() {
        return tierName;
    }
}
