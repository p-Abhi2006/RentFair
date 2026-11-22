package com.rentfair.ai.provider;

import com.rentfair.ai.dto.LlmCompletionRequest;
import com.rentfair.ai.dto.LlmCompletionResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Pluggable {@link LlmProvider} stub for OpenAI (e.g., GPT-4o, GPT-4o-mini).
 * Demonstrates provider neutrality and enables future multi-model expansion
 * without refactoring core financial advisor services.
 */
@Component
public class OpenAiLlmProvider implements LlmProvider {

    private static final String PROVIDER_NAME = "OPENAI";

    @Value("${openai.api-key:${OPENAI_API_KEY:}}")
    private String apiKey;

    @Value("${openai.model:gpt-4o-mini}")
    private String model;

    @Override
    public String getProviderName() {
        return PROVIDER_NAME;
    }

    @Override
    public boolean isAvailable() {
        return apiKey != null && !apiKey.trim().isEmpty() && !apiKey.equalsIgnoreCase("none");
    }

    @Override
    public LlmCompletionResponse generateCompletion(LlmCompletionRequest request) {
        if (!isAvailable()) {
            return LlmCompletionResponse.failure(
                    "OpenAI provider is not configured. Set OPENAI_API_KEY to enable.",
                    model,
                    PROVIDER_NAME,
                    0
            );
        }

        // Future implementation can call OpenAI /v1/chat/completions via RestClient
        return LlmCompletionResponse.failure(
            "OpenAI provider implementation pending enterprise activation.",
            model,
            PROVIDER_NAME,
            0
        );
    }
}
