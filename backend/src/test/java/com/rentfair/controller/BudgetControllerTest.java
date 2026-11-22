package com.rentfair.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rentfair.dto.finance.HousingBudgetRequestDto;
import com.rentfair.dto.finance.HousingBudgetResponseDto;
import com.rentfair.exception.GlobalExceptionHandler;
import com.rentfair.service.BudgetCalculationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class BudgetControllerTest {

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        BudgetCalculationService service = new BudgetCalculationService();
        BudgetController controller = new BudgetController(service);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("POST /api/v1/finance/budget returns 200 OK with complete budget calculation")
    void testCalculateBudgetEndpointSuccess() throws Exception {
        HousingBudgetRequestDto request = new HousingBudgetRequestDto(
                new BigDecimal("90000.00"),
                new BigDecimal("12000.00"),
                new BigDecimal("4000.00"),
                new BigDecimal("4000.00"),
                new BigDecimal("5000.00"),
                new BigDecimal("5000.00"),
                new BigDecimal("150000.00"),
                new BigDecimal("20000.00"),
                new BigDecimal("30.00")
        );

        mockMvc.perform(post("/api/v1/finance/budget")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthlyIncome").value(90000.00))
                .andExpect(jsonPath("$.totalLivingExpenses").value(30000.00))
                .andExpect(jsonPath("$.availableDisposableIncome").value(60000.00))
                .andExpect(jsonPath("$.recommendedHousingBudget").value(27000.00)) // 30% of 90k
                .andExpect(jsonPath("$.totalMonthlyExpenses").value(57000.00))
                .andExpect(jsonPath("$.rentToIncomeRatio").value(30.0))
                .andExpect(jsonPath("$.budgetHealthStatus").value("HEALTHY"))
                .andExpect(jsonPath("$.tiers").isArray());
    }

    @Test
    @DisplayName("POST /api/v1/finance/budget returns 400 Bad Request when income is null or invalid")
    void testCalculateBudgetEndpointValidationFailure() throws Exception {
        HousingBudgetRequestDto request = new HousingBudgetRequestDto();
        request.setMonthlyIncome(new BigDecimal("-1000.00"));

        mockMvc.perform(post("/api/v1/finance/budget")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }
}

