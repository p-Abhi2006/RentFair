package com.rentfair.ai.dto;

/**
 * Encapsulates a generic prompt payload sent to an underlying LLM provider.
 */
public class LlmCompletionRequest {

    private String systemInstruction;
    private String userPrompt;
    private Double temperature;
    private Integer maxOutputTokens;

    public LlmCompletionRequest() {
    }

    public LlmCompletionRequest(String systemInstruction, String userPrompt) {
        this.systemInstruction = systemInstruction;
        this.userPrompt = userPrompt;
    }

    public LlmCompletionRequest(String systemInstruction, String userPrompt, Double temperature, Integer maxOutputTokens) {
        this.systemInstruction = systemInstruction;
        this.userPrompt = userPrompt;
        this.temperature = temperature;
        this.maxOutputTokens = maxOutputTokens;
    }

    public String getSystemInstruction() {
        return systemInstruction;
    }

    public void setSystemInstruction(String systemInstruction) {
        this.systemInstruction = systemInstruction;
    }

    public String getUserPrompt() {
        return userPrompt;
    }

    public void setUserPrompt(String userPrompt) {
        this.userPrompt = userPrompt;
    }

    public Double getTemperature() {
        return temperature;
    }

    public void setTemperature(Double temperature) {
        this.temperature = temperature;
    }

    public Integer getMaxOutputTokens() {
        return maxOutputTokens;
    }

    public void setMaxOutputTokens(Integer maxOutputTokens) {
        this.maxOutputTokens = maxOutputTokens;
    }
}
