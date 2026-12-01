package com.rentfair.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rentfair.ai.dto.LlmCompletionRequest;
import com.rentfair.ai.dto.LlmCompletionResponse;
import com.rentfair.ai.provider.GeminiLlmProvider;
import com.rentfair.client.SerpApiClient;
import com.rentfair.dto.finance.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "rentfair.rate-limit.enabled=true",
        "rentfair.rate-limit.trusted-proxies=",
        "rentfair.rate-limit.tiers.ai-advisor.capacity=2",
        "rentfair.rate-limit.tiers.ai-advisor.refill-tokens=1",
        "rentfair.rate-limit.tiers.ai-advisor.refill-duration-seconds=60"
})
class AiFinancialAdvisorControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private SerpApiClient serpApiClient;

    @MockBean
    private GeminiLlmProvider geminiLlmProvider;

    private PropertyFinancialProfileDto createSampleProperty() {
        return new PropertyFinancialProfileDto(
                "p-diag-1", "Prestige Falcon City 2BHK", "Kanakapura Road",
                new BigDecimal("28000.00"), new BigDecimal("3500.00"),
                new BigDecimal("2500.00"), new BigDecimal("1500.00"),
                BigDecimal.ZERO, new BigDecimal("84000.00"),
                BigDecimal.ZERO, new BigDecimal("6000.00")
        );
    }

    private UserFinancialContextDto createSampleUserContext() {
        return new UserFinancialContextDto(
                new BigDecimal("100000.00"), new BigDecimal("30000.00"),
                new BigDecimal("15000.00"), new BigDecimal("250000.00"),
                new BigDecimal("30.00")
        );
    }

    @Test
    @DisplayName("POST /api/v1/finance/advisor/diagnose returns 200 OK with GEMINI_AI provenance when provider is available")
    void testDiagnosisWithGeminiAiSuccess() throws Exception {
        when(geminiLlmProvider.isAvailable()).thenReturn(true);
        when(geminiLlmProvider.generateCompletion(any(LlmCompletionRequest.class)))
                .thenReturn(LlmCompletionResponse.success(
                        "Excellent financial fit for Kanakapura Road with manageable lease escalation risks.",
                        "gemini-3.8-flash",
                        "GEMINI",
                        150L
                ));

        AiDiagnosisRequestDto request = new AiDiagnosisRequestDto(
                createSampleProperty(),
                createSampleUserContext(),
                "Analyze this rental for lease agreement negotiation."
        );

        mockMvc.perform(post("/api/v1/finance/advisor/diagnose")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .with(req -> {
                            req.setRemoteAddr("10.1.0.1");
                            return req;
                        }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provenance", is("GEMINI_AI")))
                .andExpect(jsonPath("$.diagnosisSummary", containsString("Excellent financial fit")))
                .andExpect(jsonPath("$.executiveVerdict", notNullValue()))
                .andExpect(jsonPath("$.calculationReferences.rentToIncomeRatio", is(28.00)))
                .andExpect(jsonPath("$.calculationReferences.totalHousingOutflow", is(35500.00)))
                .andExpect(jsonPath("$.calculationReferences.totalMoveInCost", is(118000.00)))
                .andExpect(jsonPath("$.keyRiskFactors", notNullValue()))
                .andExpect(jsonPath("$.actionPlan", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.tacticalNegotiationPoints", hasSize(greaterThanOrEqualTo(1))));
    }

    @Test
    @DisplayName("POST /api/v1/finance/advisor/diagnose falls back to RULE_BASED_FALLBACK when Gemini is unavailable")
    void testDiagnosisFallbackWhenGeminiUnavailable() throws Exception {
        when(geminiLlmProvider.isAvailable()).thenReturn(false);

        AiDiagnosisRequestDto request = new AiDiagnosisRequestDto(
                createSampleProperty(),
                createSampleUserContext()
        );

        mockMvc.perform(post("/api/v1/finance/advisor/diagnose")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .with(req -> {
                            req.setRemoteAddr("10.1.0.2");
                            return req;
                        }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provenance", is("RULE_BASED_FALLBACK")))
                .andExpect(jsonPath("$.diagnosisSummary", notNullValue()))
                .andExpect(jsonPath("$.calculationReferences.rentToIncomeRatio", is(28.00)))
                .andExpect(jsonPath("$.disclaimer", containsString("RentFair Intelligence")));
    }

    @Test
    @DisplayName("POST /api/v1/finance/advisor/ask returns 200 OK with grounded financial answers")
    void testAskQuestionEndpoint() throws Exception {
        when(geminiLlmProvider.isAvailable()).thenReturn(true);
        when(geminiLlmProvider.generateCompletion(any(LlmCompletionRequest.class)))
                .thenReturn(LlmCompletionResponse.success(
                        "Based on your monthly rent of Rs 28,000 against Rs 100,000 income, your rent is 28.0% of your income.",
                        "gemini-3.8-flash",
                        "GEMINI",
                        120L
                ));

        AiQnaRequestDto request = new AiQnaRequestDto(
                createSampleProperty(),
                createSampleUserContext(),
                "Can I comfortably afford this property with my current savings?"
        );

        mockMvc.perform(post("/api/v1/finance/advisor/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .with(req -> {
                            req.setRemoteAddr("10.1.0.3");
                            return req;
                        }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provenance", is("GEMINI_AI")))
                .andExpect(jsonPath("$.answer", containsString("28,000")))
                .andExpect(jsonPath("$.calculationReferences", notNullValue()))
                .andExpect(jsonPath("$.calculationReferences.rentToIncomeRatio", is(28.00)))
                .andExpect(jsonPath("$.relevantCalculations", hasSize(greaterThanOrEqualTo(1))));
    }

    @Test
    @DisplayName("POST /api/v1/finance/advisor/ask returns fallback answer when LLM is unavailable")
    void testAskQuestionFallback() throws Exception {
        when(geminiLlmProvider.isAvailable()).thenReturn(false);

        AiQnaRequestDto request = new AiQnaRequestDto(
                createSampleProperty(),
                createSampleUserContext(),
                "What is my move-in cost breakdown?"
        );

        mockMvc.perform(post("/api/v1/finance/advisor/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .with(req -> {
                            req.setRemoteAddr("10.1.0.4");
                            return req;
                        }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provenance", is("RULE_BASED_FALLBACK")))
                .andExpect(jsonPath("$.answer", notNullValue()))
                .andExpect(jsonPath("$.calculationReferences", notNullValue()));
    }

    @Test
    @DisplayName("POST /api/v1/finance/stress-test returns 200 OK with deterministic stress simulation")
    void testExecuteStressTestEndpoint() throws Exception {
        HousingStressTestRequestDto request = new HousingStressTestRequestDto(
                createSampleProperty(),
                createSampleUserContext()
        );

        mockMvc.perform(post("/api/v1/finance/stress-test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .with(req -> {
                            req.setRemoteAddr("10.1.0.5");
                            return req;
                        }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.property.propertyId", is("p-diag-1")))
                .andExpect(jsonPath("$.overallResilienceGrade", isOneOf("HIGHLY_RESILIENT", "MODERATELY_VULNERABLE", "HIGH_RISK", "CRITICAL_DEFICIT")))
                .andExpect(jsonPath("$.baselinePosition", notNullValue()))
                .andExpect(jsonPath("$.incomeShockScenario", notNullValue()))
                .andExpect(jsonPath("$.rentEscalationScenario", notNullValue()))
                .andExpect(jsonPath("$.expenseInflationScenario", notNullValue()))
                .andExpect(jsonPath("$.compoundCrisisScenario", notNullValue()))
                .andExpect(jsonPath("$.allScenarios").isMap());
    }

    @Test
    @DisplayName("POST validation: Returns 400 Bad Request on missing property or invalid financial inputs")
    void testValidationErrors() throws Exception {
        // Missing property in diagnosis
        AiDiagnosisRequestDto invalidDiagnosis = new AiDiagnosisRequestDto();
        invalidDiagnosis.setUserProfile(createSampleUserContext());

        mockMvc.perform(post("/api/v1/finance/advisor/diagnose")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidDiagnosis))
                        .with(req -> {
                            req.setRemoteAddr("10.1.0.6");
                            return req;
                        }))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("VALIDATION_FAILED")));

        // Blank question in Q&A
        AiQnaRequestDto blankQna = new AiQnaRequestDto(
                createSampleProperty(),
                createSampleUserContext(),
                "   "
        );

        mockMvc.perform(post("/api/v1/finance/advisor/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blankQna))
                        .with(req -> {
                            req.setRemoteAddr("10.1.0.6");
                            return req;
                        }))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("VALIDATION_FAILED")));

        // Negative rent in stress test
        PropertyFinancialProfileDto invalidProp = createSampleProperty();
        invalidProp.setMonthlyRent(new BigDecimal("-500.00"));
        HousingStressTestRequestDto invalidStress = new HousingStressTestRequestDto(
                invalidProp,
                createSampleUserContext()
        );

        mockMvc.perform(post("/api/v1/finance/stress-test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidStress))
                        .with(req -> {
                            req.setRemoteAddr("10.1.0.6");
                            return req;
                        }))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("VALIDATION_FAILED")));
    }

    @Test
    @DisplayName("Rate Limiting: Throttles AI Advisor requests when client IP exceeds capacity")
    void testAiAdvisorRateLimiting() throws Exception {
        when(geminiLlmProvider.isAvailable()).thenReturn(false);
        String clientIp = "10.1.0.7";

        AiDiagnosisRequestDto request = new AiDiagnosisRequestDto(
                createSampleProperty(),
                createSampleUserContext()
        );

        String json = objectMapper.writeValueAsString(request);

        // Capacity is 2 tokens: first 2 requests succeed
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/v1/finance/advisor/diagnose")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json)
                            .with(req -> {
                                req.setRemoteAddr(clientIp);
                                return req;
                            }))
                    .andExpect(status().isOk());
        }

        // 3rd request from same IP must be throttled with 429
        mockMvc.perform(post("/api/v1/finance/advisor/diagnose")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json)
                        .with(req -> {
                            req.setRemoteAddr(clientIp);
                            return req;
                        }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.status", is(429)))
                .andExpect(jsonPath("$.error", is("RATE_LIMIT_EXCEEDED")))
                .andExpect(jsonPath("$.path", is("/api/v1/finance/advisor/diagnose")));
    }

    @Test
    @DisplayName("POST /api/v1/finance/advisor/diagnose handles null savings gracefully and returns 200 OK")
    void testDiagnosisWithNullSavingsSucceeds() throws Exception {
        when(geminiLlmProvider.isAvailable()).thenReturn(false);

        UserFinancialContextDto userNoSavings = new UserFinancialContextDto(
                new BigDecimal("100000.00"), new BigDecimal("30000.00"),
                new BigDecimal("15000.00"), null, // null savings
                new BigDecimal("30.00")
        );

        AiDiagnosisRequestDto request = new AiDiagnosisRequestDto(
                createSampleProperty(),
                userNoSavings,
                "Can I afford this?"
        );

        mockMvc.perform(post("/api/v1/finance/advisor/diagnose")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .with(req -> {
                            req.setRemoteAddr("10.1.0.8");
                            return req;
                        }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provenance", is("RULE_BASED_FALLBACK")))
                .andExpect(jsonPath("$.executiveVerdict", notNullValue()))
                .andExpect(jsonPath("$.calculationReferences.monthlyIncome", is(100000.00)));
    }
}
