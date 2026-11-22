package com.rentfair.ai.provider;

import com.rentfair.ai.dto.LlmCompletionRequest;
import com.rentfair.ai.dto.LlmCompletionResponse;

/**
 * Universal interface for Large Language Model providers.
 * Isolates provider-specific communication protocols and payload structures.
 */
public interface LlmProvider {

    /**
     * Identifies the provider (e.g. "GEMINI", "OPENAI").
     */
    String getProviderName();

    /**
     * Checks if this provider is actively configured with valid credentials.
     */
    boolean isAvailable();

    /**
     * Executes completion request against the provider.
     */
    LlmCompletionResponse generateCompletion(LlmCompletionRequest request);
}
