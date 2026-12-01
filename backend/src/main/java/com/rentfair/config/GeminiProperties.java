package com.rentfair.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuration properties for Google Gemini API integration.
 * API keys and sensitive settings are read exclusively from environment variables or properties.
 */
@Component
@ConfigurationProperties(prefix = "gemini")
public class GeminiProperties {

    private String apiKey;
    private String baseUrl = "https://generativelanguage.googleapis.com/v1beta/models";
    private String model = "gemini-3.8-flash";
    private int timeoutSeconds = 15;
    private double temperature = 0.2;
    private int maxOutputTokens = 1024;

    public boolean isConfigured() {
        return apiKey != null && !apiKey.trim().isEmpty() && !apiKey.equalsIgnoreCase("none");
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl != null && !baseUrl.trim().isEmpty() ? baseUrl : "https://generativelanguage.googleapis.com/v1beta/models";
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model != null && !model.trim().isEmpty() ? model : "gemini-3.8-flash";
    }

    public int getTimeoutSeconds() {
        return timeoutSeconds > 0 ? timeoutSeconds : 15;
    }

    public void setTimeoutSeconds(int timeoutSeconds) {
        this.timeoutSeconds = timeoutSeconds;
    }

    public double getTemperature() {
        return temperature >= 0.0 && temperature <= 1.0 ? temperature : 0.2;
    }

    public void setTemperature(double temperature) {
        this.temperature = temperature;
    }

    public int getMaxOutputTokens() {
        return maxOutputTokens > 0 ? maxOutputTokens : 1024;
    }

    public void setMaxOutputTokens(int maxOutputTokens) {
        this.maxOutputTokens = maxOutputTokens;
    }
}
