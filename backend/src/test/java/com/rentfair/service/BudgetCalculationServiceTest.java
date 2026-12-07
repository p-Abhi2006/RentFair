package com.rentfair.service;

import com.rentfair.dto.finance.HousingBudgetRequestDto;
import com.rentfair.dto.finance.HousingBudgetResponseDto;
import com.rentfair.exception.InvalidFinancialInputException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class BudgetCalculationServiceTest {

    private BudgetCalculationService service;

    @BeforeEach
    void setUp() {
        service = new BudgetCalculationService();
    }

    @Test
    @DisplayName("Calculates balanced housing budget correctly with 30% default threshold")
    void testBalancedBudgetCalculation() {
        HousingBudgetRequestDto request = new HousingBudgetRequestDto(
                new BigDecimal("100000.00"), // Income: 1,00,000
                new BigDecimal("15000.00"),  // Food: 15,000
                new BigDecimal("5000.00"),   // Transit: 5,000
                new BigDecimal("5000.00"),   // Utilities: 5,000
                new BigDecimal("10000.00"),  // Debt: 10,000
                new BigDecimal("5000.00"),   // Other: 5,000 (Total non-housing: 40,000)
                new BigDecimal("200000.00"), // Current savings: 2,00,000
                new BigDecimal("20000.00"),  // Target savings: 20,000
                new BigDecimal("30.00")      // 30% threshold
        );

        HousingBudgetResponseDto response = service.calculateBudget(request);

        assertNotNull(response);
        assertEquals(new BigDecimal("100000.00"), response.getMonthlyIncome());
        assertEquals(new BigDecimal("40000.00"), response.getTotalLivingExpenses());
        assertEquals(new BigDecimal("60000.00"), response.getAvailableDisposableIncome());
        assertEquals(new BigDecimal("30000.00"), response.getRecommendedHousingBudget());
        assertEquals(new BigDecimal("70000.00"), response.getTotalMonthlyExpenses());
        assertEquals(new BigDecimal("30000.00"), response.getDisposableIncomeAfterHousing());
        assertEquals(new BigDecimal("30000.00"), response.getEstimatedMonthlySavings());
        assertEquals(new BigDecimal("360000.00"), response.getEstimatedAnnualSavings());
        assertEquals(new BigDecimal("10000.00"), response.getSavingsTargetShortfallOrSurplus());

        // Ratios
        assertEquals(new BigDecimal("30.0"), response.getRentToIncomeRatio());
        assertEquals(new BigDecimal("70.0"), response.getTotalExpenseRatio());
        assertEquals(new BigDecimal("10.0"), response.getDebtToIncomeRatio());
        assertEquals("HEALTHY", response.getBudgetHealthStatus());

        // Emergency runway: 200,000 / 70,000 = 2.9 months
        assertEquals(new BigDecimal("2.9"), response.getEmergencyFundMonths());

        // Tiers
        assertNotNull(response.getTiers());
        assertEquals(3, response.getTiers().size()); // 25%, 30%, 35% (30% is custom so no duplicate)
        assertEquals(new BigDecimal("25000.00"), response.getTiers().get(0).getMaxMonthlyRent());
        assertEquals(new BigDecimal("30000.00"), response.getTiers().get(1).getMaxMonthlyRent());
        assertEquals(new BigDecimal("35000.00"), response.getTiers().get(2).getMaxMonthlyRent());
    }

    @Test
    @DisplayName("Respects configurable custom housing ratio threshold (e.g. 22%)")
    void testConfigurableThreshold() {
        HousingBudgetRequestDto request = new HousingBudgetRequestDto(
                new BigDecimal("120000.00"),
                new BigDecimal("10000.00"),
                new BigDecimal("5000.00"),
                new BigDecimal("5000.00"),
                new BigDecimal("0.00"),
                new BigDecimal("5000.00"),
                new BigDecimal("500000.00"),
                new BigDecimal("40000.00"),
                new BigDecimal("22.00") // Custom: 22%
        );

        HousingBudgetResponseDto response = service.calculateBudget(request);

        // Recommended budget: 120,000 * 0.22 = 26,400.00
        assertEquals(new BigDecimal("26400.00"), response.getRecommendedHousingBudget());
        assertEquals(new BigDecimal("22.0"), response.getRentToIncomeRatio());

        // 4 tiers should be present (Conservative 25%, Balanced 30%, Stretched 35%, Custom 22%)
        assertEquals(4, response.getTiers().size());
    }

    @Test
    @DisplayName("Correctly flags DEFICIT when non-housing expenses exceed monthly income")
    void testDeficitBudgetProfile() {
        HousingBudgetRequestDto request = new HousingBudgetRequestDto(
                new BigDecimal("50000.00"),
                new BigDecimal("25000.00"),
                new BigDecimal("10000.00"),
                new BigDecimal("8000.00"),
                new BigDecimal("12000.00"),
                new BigDecimal("5000.00"), // Total living: 60,000 > 50,000
                new BigDecimal("10000.00"),
                new BigDecimal("5000.00"),
                new BigDecimal("30.00")
        );

        HousingBudgetResponseDto response = service.calculateBudget(request);

        assertEquals("DEFICIT", response.getBudgetHealthStatus());
        assertEquals(new BigDecimal("0.00"), response.getRecommendedHousingBudget());
        assertTrue(response.getAvailableDisposableIncome().compareTo(BigDecimal.ZERO) < 0);
        assertTrue(response.getActionableInsights().stream().anyMatch(i -> i.contains("Critical")));
    }

    @Test
    @DisplayName("Identifies high debt burden when debt exceeds 20% of income")
    void testHighDebtWarning() {
        HousingBudgetRequestDto request = new HousingBudgetRequestDto(
                new BigDecimal("80000.00"),
                new BigDecimal("10000.00"),
                new BigDecimal("5000.00"),
                new BigDecimal("4000.00"),
                new BigDecimal("25000.00"), // Debt: 31.25% of income
                new BigDecimal("5000.00"),
                new BigDecimal("50000.00"),
                new BigDecimal("10000.00"),
                new BigDecimal("30.00")
        );

        HousingBudgetResponseDto response = service.calculateBudget(request);

        assertEquals(new BigDecimal("31.3"), response.getDebtToIncomeRatio());
        assertTrue(response.getActionableInsights().stream().anyMatch(i -> i.contains("Debt notice")));
    }

    @Test
    @DisplayName("Throws InvalidFinancialInputException on null or negative income")
    void testInvalidIncomeValidation() {
        HousingBudgetRequestDto nullIncome = new HousingBudgetRequestDto();
        assertThrows(InvalidFinancialInputException.class, () -> service.calculateBudget(nullIncome));

        HousingBudgetRequestDto negativeIncome = new HousingBudgetRequestDto();
        negativeIncome.setMonthlyIncome(new BigDecimal("-5000.00"));
        assertThrows(InvalidFinancialInputException.class, () -> service.calculateBudget(negativeIncome));

        HousingBudgetRequestDto zeroIncome = new HousingBudgetRequestDto();
        zeroIncome.setMonthlyIncome(BigDecimal.ZERO);
        assertThrows(InvalidFinancialInputException.class, () -> service.calculateBudget(zeroIncome));
    }

    @Test
    @DisplayName("Throws InvalidFinancialInputException on negative expenses")
    void testNegativeExpenseValidation() {
        HousingBudgetRequestDto request = new HousingBudgetRequestDto();
        request.setMonthlyIncome(new BigDecimal("75000.00"));
        request.setFoodExpenses(new BigDecimal("-100.00"));
        assertThrows(InvalidFinancialInputException.class, () -> service.calculateBudget(request));
    }

    @Test
    @DisplayName("Throws InvalidFinancialInputException on invalid custom housing ratio")
    void testInvalidCustomRatioValidation() {
        HousingBudgetRequestDto tooLow = new HousingBudgetRequestDto();
        tooLow.setMonthlyIncome(new BigDecimal("75000.00"));
        tooLow.setCustomHousingRatioPercentage(new BigDecimal("5.00")); // < 10%
        assertThrows(InvalidFinancialInputException.class, () -> service.calculateBudget(tooLow));

        HousingBudgetRequestDto tooHigh = new HousingBudgetRequestDto();
        tooHigh.setMonthlyIncome(new BigDecimal("75000.00"));
        tooHigh.setCustomHousingRatioPercentage(new BigDecimal("75.00")); // > 60%
        assertThrows(InvalidFinancialInputException.class, () -> service.calculateBudget(tooHigh));
    }

    @Test
    @DisplayName("Rejects positive income below 0.005 while keeping 0.005, normal, zero, and negative behavior consistent")
    void testSubCentIncomePrecisionAndRoundingBoundaries() {
        // Below 0.005: cannot be represented as positive at 2-decimal currency precision -> reject cleanly
        HousingBudgetRequestDto subHalfCent = new HousingBudgetRequestDto();
        subHalfCent.setMonthlyIncome(new BigDecimal("0.004"));
        subHalfCent.setFoodExpenses(new BigDecimal("0.002"));
        assertThrows(InvalidFinancialInputException.class, () -> service.calculateBudget(subHalfCent));

        // Exactly 0.005 rounds HALF_UP to 0.01 cleanly and keeps all ratios consistent at 2-decimal precision
        HousingBudgetRequestDto exactHalfCent = new HousingBudgetRequestDto();
        exactHalfCent.setMonthlyIncome(new BigDecimal("0.005"));
        exactHalfCent.setFoodExpenses(new BigDecimal("0.005"));
        HousingBudgetResponseDto halfResp = assertDoesNotThrow(() -> service.calculateBudget(exactHalfCent));
        assertEquals(new BigDecimal("0.01"), halfResp.getMonthlyIncome());
        assertEquals(new BigDecimal("0.01"), halfResp.getTotalLivingExpenses());
        assertEquals(new BigDecimal("0.00"), halfResp.getRecommendedHousingBudget());
        assertEquals(new BigDecimal("0.0"), halfResp.getRentToIncomeRatio());
        assertEquals(new BigDecimal("100.0"), halfResp.getTotalExpenseRatio());

        // Zero and tiny negative remain rejected
        HousingBudgetRequestDto zeroIncome = new HousingBudgetRequestDto();
        zeroIncome.setMonthlyIncome(new BigDecimal("0.000"));
        assertThrows(InvalidFinancialInputException.class, () -> service.calculateBudget(zeroIncome));

        HousingBudgetRequestDto tinyNegative = new HousingBudgetRequestDto();
        tinyNegative.setMonthlyIncome(new BigDecimal("-0.001"));
        assertThrows(InvalidFinancialInputException.class, () -> service.calculateBudget(tinyNegative));
    }
}

