package com.rentfair.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GeminiPropertiesTest {

    @Test
    @DisplayName("Default configuration uses gemini-3.8-flash, LOW thinking, and 2048 maxOutputTokens")
    void testDefaultConfigurationValues() {
        GeminiProperties props = new GeminiProperties();

        assertEquals("gemini-3.8-flash", props.getModel());
        assertEquals("LOW", props.getThinkingLevel());
        assertEquals(2048, props.getMaxOutputTokens());
        assertEquals(15, props.getTimeoutSeconds());
        assertFalse(props.isConfigured());
    }

    @Test
    @DisplayName("Rejects placeholder, blank, and none API keys while accepting valid keys")
    void testPlaceholderKeyRejection() {
        GeminiProperties props = new GeminiProperties();

        for (String invalid : new String[]{
                null,
                "",
                "   ",
                "none",
                "NONE",
                "null",
                "changeme",
                "your_gemini_api_key_here",
                "YOUR_GEMINI_API_KEY_HERE",
                "<GEMINI_API_KEY>"
        }) {
            props.setApiKey(invalid);
            assertFalse(props.isConfigured(), "Expected unconfigured for placeholder key: " + invalid);
        }

        props.setApiKey("  valid-runtime-secret-token  ");
        assertTrue(props.isConfigured());
        assertEquals("valid-runtime-secret-token", props.getApiKey());
    }

    @Test
    @DisplayName("Trims model name cleanly and normalizes thinking levels safely")
    void testModelTrimmingAndThinkingLevelNormalization() {
        GeminiProperties props = new GeminiProperties();

        props.setModel("  gemini-3.8-flash  ");
        assertEquals("gemini-3.8-flash", props.getModel());

        props.setModel("   ");
        assertEquals("gemini-3.8-flash", props.getModel());

        props.setThinkingLevel("minimal");
        assertEquals("MINIMAL", props.getThinkingLevel());

        props.setThinkingLevel("off");
        assertNull(props.getThinkingLevel());

        props.setThinkingLevel("unsupported_mode");
        assertEquals("LOW", props.getThinkingLevel());
    }
}
