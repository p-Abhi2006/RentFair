package com.rentfair.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rentfair.dto.finance.*;
import com.rentfair.exception.GlobalExceptionHandler;
import com.rentfair.service.AffordabilityCalculationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AffordabilityControllerTest {

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        AffordabilityCalculationService service = new AffordabilityCalculationService();
        AffordabilityController controller = new AffordabilityController(service);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("POST /api/v1/finance/affordability/evaluate returns 200 OK with full affordability analysis")
    void testEvaluatePropertyEndpoint() throws Exception {
        PropertyFinancialProfileDto property = new PropertyFinancialProfileDto(
                "p-101", "2 BHK Prime", "Whitefield",
                new BigDecimal("25000.00"), new BigDecimal("3000.00"),
                new BigDecimal("2000.00"), new BigDecimal("1000.00"),
                BigDecimal.ZERO, new BigDecimal("75000.00"),
                BigDecimal.ZERO, new BigDecimal("5000.00")
        );

        UserFinancialContextDto user = new UserFinancialContextDto(
                new BigDecimal("90000.00"), new BigDecimal("25000.00"),
                new BigDecimal("15000.00"), new BigDecimal("250000.00"),
                new BigDecimal("30.00")
        );

        SingleAffordabilityRequestDto request = new SingleAffordabilityRequestDto(property, user);

        mockMvc.perform(post("/api/v1/finance/affordability/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalMonthlyHousingOutflow").value(31000.00))
                .andExpect(jsonPath("$.totalMoveInCost").value(105000.00)) // 75k deposit + 25k 1st mo + 5k moving
                .andExpect(jsonPath("$.monthlyAffordabilityStatus").value("MODERATE"))
                .andExpect(jsonPath("$.overallVerdict").value("RECOMMENDED"));
    }

    @Test
    @DisplayName("POST /api/v1/finance/affordability/compare returns 200 OK with multi-property rankings")
    void testComparePropertiesEndpoint() throws Exception {
        PropertyFinancialProfileDto p1 = new PropertyFinancialProfileDto(
                "p-1", "Budget Flat", "Whitefield",
                new BigDecimal("20000.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("60000.00"), BigDecimal.ZERO, BigDecimal.ZERO
        );
        PropertyFinancialProfileDto p2 = new PropertyFinancialProfileDto(
                "p-2", "Luxury Villa", "Indiranagar",
                new BigDecimal("50000.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("150000.00"), BigDecimal.ZERO, BigDecimal.ZERO
        );

        UserFinancialContextDto user = new UserFinancialContextDto(
                new BigDecimal("100000.00"), new BigDecimal("30000.00"),
                new BigDecimal("20000.00"), new BigDecimal("300000.00"),
                new BigDecimal("30.00")
        );

        MultiPropertyComparisonRequestDto request = new MultiPropertyComparisonRequestDto(
                List.of(p1, p2), user
        );

        mockMvc.perform(post("/api/v1/finance/affordability/compare")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.evaluatedProperties").isArray())
                .andExpect(jsonPath("$.bestChoicePropertyId").value("p-1"))
                .andExpect(jsonPath("$.monthlyOutflowRankings").isMap());
    }

    @Test
    @DisplayName("POST /api/v1/finance/affordability/evaluate returns 400 Bad Request on invalid rent")
    void testValidationFailure() throws Exception {
        PropertyFinancialProfileDto invalid = new PropertyFinancialProfileDto();
        invalid.setMonthlyRent(new BigDecimal("-100.00")); // negative

        UserFinancialContextDto user = new UserFinancialContextDto(
                new BigDecimal("80000.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("30.00")
        );

        SingleAffordabilityRequestDto request = new SingleAffordabilityRequestDto(invalid, user);

        mockMvc.perform(post("/api/v1/finance/affordability/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }
}

