package com.rentfair.ai.dto;

/**
 * Standard completion response returned by any LLM provider implementation.
 */
public class LlmCompletionResponse {

    private String content;
    private String modelName;
    private String providerName;
    private boolean success;
    private String errorMessage;
    private long latencyMs;

    public LlmCompletionResponse() {
    }

    public static LlmCompletionResponse success(String content, String modelName, String providerName, long latencyMs) {
        LlmCompletionResponse res = new LlmCompletionResponse();
        res.setContent(content);
        res.setModelName(modelName);
        res.setProviderName(providerName);
        res.setSuccess(true);
        res.setLatencyMs(latencyMs);
        return res;
    }

    public static LlmCompletionResponse failure(String errorMessage, String modelName, String providerName, long latencyMs) {
        LlmCompletionResponse res = new LlmCompletionResponse();
        res.setErrorMessage(errorMessage);
        res.setModelName(modelName);
        res.setProviderName(providerName);
        res.setSuccess(false);
        res.setLatencyMs(latencyMs);
        return res;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public String getProviderName() {
        return providerName;
    }

    public void setProviderName(String providerName) {
        this.providerName = providerName;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public long getLatencyMs() {
        return latencyMs;
    }

    public void setLatencyMs(long latencyMs) {
        this.latencyMs = latencyMs;
    }
}
