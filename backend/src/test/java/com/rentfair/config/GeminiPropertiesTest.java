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
    @DisplayName("Trims model name cleanly and validates documented gemini-3.8-flash thinking levels")
    void testModelTrimmingAndThinkingLevelNormalization() {
        GeminiProperties props = new GeminiProperties();

        props.setModel("  gemini-3.8-flash  ");
        assertEquals("gemini-3.8-flash", props.getModel());

        props.setModel("   ");
        assertEquals("gemini-3.8-flash", props.getModel());

        props.setThinkingLevel("low");
        assertEquals("LOW", props.getThinkingLevel());
        props.setThinkingLevel(" medium ");
        assertEquals("MEDIUM", props.getThinkingLevel());
        props.setThinkingLevel("HIGH");
        assertEquals("HIGH", props.getThinkingLevel());

        props.setThinkingLevel("off");
        assertNull(props.getThinkingLevel());
        props.setThinkingLevel("NONE");
        assertNull(props.getThinkingLevel());
        props.setThinkingLevel("   ");
        assertNull(props.getThinkingLevel());
        props.setThinkingLevel(null);
        assertNull(props.getThinkingLevel());
    }

    @Test
    @DisplayName("Rejects unsupported MINIMAL level for gemini-3.8-flash and invalid thinking levels without leaking secrets")
    void testRejectsUnsupportedAndInvalidThinkingLevels() {
        GeminiProperties props = new GeminiProperties();
        props.setApiKey("super-secret-gemini-api-key-999");

        props.setThinkingLevel("minimal");
        IllegalStateException minimalValidateError = assertThrows(IllegalStateException.class, props::validate);
        assertTrue(minimalValidateError.getMessage().contains("MINIMAL"));
        assertTrue(minimalValidateError.getMessage().contains("gemini-3.8-flash"));
        assertFalse(minimalValidateError.getMessage().contains("super-secret-gemini-api-key-999"));

        IllegalStateException minimalGetterError = assertThrows(IllegalStateException.class, props::getThinkingLevel);
        assertTrue(minimalGetterError.getMessage().contains("MINIMAL"));

        // Overriding model to a separate model before/after setting MINIMAL does not hit binding-order failures
        props.setModel("gemini-custom-override");
        assertEquals("MINIMAL", props.getThinkingLevel());
        assertDoesNotThrow(props::validate);

        // Switching back to gemini-3.8-flash fails validation safely
        props.setModel("gemini-3.8-flash");
        assertThrows(IllegalStateException.class, props::validate);

        IllegalStateException invalidError = assertThrows(IllegalStateException.class,
                () -> props.setThinkingLevel("unsupported_mode"));
        assertTrue(invalidError.getMessage().contains("unsupported_mode"));
        assertFalse(invalidError.getMessage().contains("super-secret-gemini-api-key-999"));

        props.setThinkingLevel("LOW");
        assertDoesNotThrow(props::validate);
    }
}
