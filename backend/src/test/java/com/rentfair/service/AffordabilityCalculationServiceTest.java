package com.rentfair.service;

import com.rentfair.dto.finance.*;
import com.rentfair.exception.InvalidFinancialInputException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AffordabilityCalculationServiceTest {

    private AffordabilityCalculationService service;

    @BeforeEach
    void setUp() {
        service = new AffordabilityCalculationService();
    }

    @Test
    @DisplayName("Evaluates a comfortable property with well-funded move-in capital")
    void testComfortableAffordabilityAndWellFundedMoveIn() {
        PropertyFinancialProfileDto property = new PropertyFinancialProfileDto(
                "prop-1",
                "2 BHK Whitefield Apartment",
                "Whitefield",
                new BigDecimal("22000.00"), // Rent
                new BigDecimal("3000.00"),  // Maintenance
                new BigDecimal("2000.00"),  // Utilities
                new BigDecimal("1000.00"),  // Commute
                new BigDecimal("0.00"),     // Other
                new BigDecimal("66000.00"), // Deposit (3 mo)
                new BigDecimal("0.00"),     // Brokerage
                new BigDecimal("5000.00")   // Moving costs
        );

        UserFinancialContextDto user = new UserFinancialContextDto(
                new BigDecimal("100000.00"), // Income: 1,00,000
                new BigDecimal("30000.00"),  // Living: 30,000
                new BigDecimal("20000.00"),  // Savings target: 20,000
                new BigDecimal("300000.00"), // Current savings: 3,00,000
                new BigDecimal("30.00")
        );

        SingleAffordabilityResponseDto response = service.evaluateProperty(property, user);

        assertNotNull(response);

        // Monthly calculations
        // Total housing: 22k + 3k + 2k + 1k = 28,000
        assertEquals(new BigDecimal("28000.00"), response.getTotalMonthlyHousingOutflow());
        // Total monthly: 30k + 28k = 58,000
        assertEquals(new BigDecimal("58000.00"), response.getTotalMonthlyExpenses());
        // Remaining disposable: 100k - 58k = 42,000
        assertEquals(new BigDecimal("42000.00"), response.getRemainingDisposableCash());
        // Savings delta: 42k - 20k target = +22,000 surplus
        assertEquals(new BigDecimal("22000.00"), response.getMonthlySavingsDelta());
        // Ratios: 22% rent, 28% total housing, 58% total outflow
        assertEquals(new BigDecimal("22.0"), response.getRentToIncomeRatio());
        assertEquals(new BigDecimal("28.0"), response.getHousingCostRatio());
        assertEquals(new BigDecimal("58.0"), response.getTotalExpenseRatio());
        assertEquals("COMFORTABLE", response.getMonthlyAffordabilityStatus());

        // Move-in calculations
        // Total move-in: 66k (deposit) + 22k (1st month) + 0 (brokerage) + 5k (moving) = 93,000
        assertEquals(new BigDecimal("93000.00"), response.getTotalMoveInCost());
        // Remaining savings: 300k - 93k = 207,000
        assertEquals(new BigDecimal("207000.00"), response.getRemainingSavingsAfterMoveIn());
        // Drain: 93,000 / 300,000 = 31.0%
        assertEquals(new BigDecimal("31.0"), response.getMoveInDrainPercentage());
        // Runway: 207,000 / 58,000 = 3.6 months
        assertEquals(new BigDecimal("3.6"), response.getPostMoveInEmergencyRunwayMonths());
        assertEquals("WELL_FUNDED", response.getMoveInAffordabilityStatus());

        // Overall
        assertEquals("RECOMMENDED", response.getOverallVerdict());
        assertFalse(response.getActionableInsights().isEmpty());
    }

    @Test
    @DisplayName("Correctly identifies SEVERE_BURDEN when housing outflow exceeds 50% of income")
    void testOverBudgetPropertyStrainedCashFlow() {
        PropertyFinancialProfileDto expensiveProperty = new PropertyFinancialProfileDto(
                "prop-2",
                "3 BHK Luxury Penthouse",
                "Indiranagar",
                new BigDecimal("42000.00"), // Rent: 52.5% of income
                new BigDecimal("5000.00"),
                new BigDecimal("3000.00"),
                new BigDecimal("2000.00"),
                new BigDecimal("0.00"),
                new BigDecimal("126000.00"),
                new BigDecimal("20000.00"),
                new BigDecimal("10000.00")
        );

        UserFinancialContextDto modestUser = new UserFinancialContextDto(
                new BigDecimal("80000.00"), // Income: 80,000
                new BigDecimal("35000.00"), // Living: 35,000
                new BigDecimal("15000.00"),
                new BigDecimal("200000.00"),
                new BigDecimal("30.00")
        );

        SingleAffordabilityResponseDto response = service.evaluateProperty(expensiveProperty, modestUser);

        // Housing outflow: 42k + 5k + 3k + 2k = 52,000 (65.0% of income)
        assertEquals(new BigDecimal("52000.00"), response.getTotalMonthlyHousingOutflow());
        assertEquals(new BigDecimal("65.0"), response.getHousingCostRatio());
        // Total monthly: 35k + 52k = 87,000 > 80,000 income
        assertTrue(response.getRemainingDisposableCash().compareTo(BigDecimal.ZERO) < 0);
        assertEquals("SEVERE_BURDEN", response.getMonthlyAffordabilityStatus());
        assertEquals("HIGH_RISK", response.getOverallVerdict());
    }

    @Test
    @DisplayName("Identifies INSUFFICIENT_FUNDS when upfront move-in capital exceeds liquid savings")
    void testInsufficientLiquidSavingsForDeposit() {
        PropertyFinancialProfileDto highDepositProperty = new PropertyFinancialProfileDto(
                "prop-3",
                "2 BHK HSR Layout",
                "HSR Layout",
                new BigDecimal("30000.00"),
                new BigDecimal("2000.00"),
                new BigDecimal("2000.00"),
                new BigDecimal("1000.00"),
                new BigDecimal("0.00"),
                new BigDecimal("150000.00"), // 5 months deposit = 1,50,000
                new BigDecimal("30000.00"),  // 1 month brokerage = 30,000
                new BigDecimal("10000.00")   // Moving = 10,000
        ); // Total move-in = 150k + 30k + 30k + 10k = 2,20,000

        UserFinancialContextDto lowSavingsUser = new UserFinancialContextDto(
                new BigDecimal("120000.00"),
                new BigDecimal("40000.00"),
                new BigDecimal("20000.00"),
                new BigDecimal("100000.00"), // Only 1,00,000 liquid savings
                new BigDecimal("30.00")
        );

        SingleAffordabilityResponseDto response = service.evaluateProperty(highDepositProperty, lowSavingsUser);

        assertEquals(new BigDecimal("220000.00"), response.getTotalMoveInCost());
        // Remaining savings: 100k - 220k = -120,000
        assertEquals(new BigDecimal("-120000.00"), response.getRemainingSavingsAfterMoveIn());
        assertEquals("INSUFFICIENT_FUNDS", response.getMoveInAffordabilityStatus());
        assertEquals("HIGH_RISK", response.getOverallVerdict());
    }

    @Test
    @DisplayName("Throws InvalidFinancialInputException on null or negative inputs")
    void testNegativeAndZeroInputValidation() {
        PropertyFinancialProfileDto invalidRent = new PropertyFinancialProfileDto();
        invalidRent.setMonthlyRent(new BigDecimal("-500.00"));
        UserFinancialContextDto validUser = new UserFinancialContextDto(
                new BigDecimal("80000.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("30.00")
        );
        assertThrows(InvalidFinancialInputException.class, () -> service.evaluateProperty(invalidRent, validUser));

        PropertyFinancialProfileDto validProp = new PropertyFinancialProfileDto();
        validProp.setMonthlyRent(new BigDecimal("25000.00"));
        UserFinancialContextDto negativeIncome = new UserFinancialContextDto(
                new BigDecimal("-1000.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("30.00")
        );
        assertThrows(InvalidFinancialInputException.class, () -> service.evaluateProperty(validProp, negativeIncome));
    }

    @Test
    @DisplayName("Compares multiple rental properties and selects the financially optimal choice")
    void testMultiPropertyComparisonAndRanking() {
        PropertyFinancialProfileDto propA = new PropertyFinancialProfileDto(
                "A", "Affordable Whitefield", "Whitefield",
                new BigDecimal("20000.00"), new BigDecimal("2000.00"),
                new BigDecimal("1500.00"), new BigDecimal("1000.00"),
                BigDecimal.ZERO, new BigDecimal("60000.00"),
                BigDecimal.ZERO, new BigDecimal("5000.00")
        ); // Housing outflow: 24,500

        PropertyFinancialProfileDto propB = new PropertyFinancialProfileDto(
                "B", "Moderate Marathahalli", "Marathahalli",
                new BigDecimal("28000.00"), new BigDecimal("3000.00"),
                new BigDecimal("2000.00"), new BigDecimal("1500.00"),
                BigDecimal.ZERO, new BigDecimal("84000.00"),
                BigDecimal.ZERO, new BigDecimal("5000.00")
        ); // Housing outflow: 34,500

        PropertyFinancialProfileDto propC = new PropertyFinancialProfileDto(
                "C", "Expensive Indiranagar", "Indiranagar",
                new BigDecimal("45000.00"), new BigDecimal("5000.00"),
                new BigDecimal("3000.00"), new BigDecimal("2000.00"),
                BigDecimal.ZERO, new BigDecimal("150000.00"),
                new BigDecimal("45000.00"), new BigDecimal("10000.00")
        ); // Housing outflow: 55,000

        UserFinancialContextDto user = new UserFinancialContextDto(
                new BigDecimal("100000.00"),
                new BigDecimal("30000.00"),
                new BigDecimal("20000.00"),
                new BigDecimal("300000.00"),
                new BigDecimal("30.00")
        );

        MultiPropertyComparisonRequestDto request = new MultiPropertyComparisonRequestDto(
                List.of(propA, propB, propC),
                user
        );

        MultiPropertyComparisonResponseDto comparison = service.compareProperties(request);

        assertNotNull(comparison);
        assertEquals(3, comparison.getEvaluatedProperties().size());
        assertEquals("A", comparison.getBestChoicePropertyId());
        assertTrue(comparison.getBestChoiceRationale().contains("Affordable Whitefield"));
        assertFalse(comparison.getComparativeInsights().isEmpty());

        // Check rankings
        assertEquals(new BigDecimal("24500.00"), comparison.getMonthlyOutflowRankings().get("Affordable Whitefield"));
        assertEquals(new BigDecimal("34500.00"), comparison.getMonthlyOutflowRankings().get("Moderate Marathahalli"));
        assertEquals(new BigDecimal("55000.00"), comparison.getMonthlyOutflowRankings().get("Expensive Indiranagar"));
    }

    @Test
    @DisplayName("Handles null currentSavings without throwing NPE and marks move-in status UNAVAILABLE")
    void testEvaluatePropertyWithNullSavings() {
        PropertyFinancialProfileDto prop = new PropertyFinancialProfileDto(
                "prop-null-savings", "Standard Apartment", "Bellandur",
                new BigDecimal("25000.00"), new BigDecimal("3000.00"),
                new BigDecimal("2000.00"), new BigDecimal("1000.00"),
                BigDecimal.ZERO, new BigDecimal("75000.00"),
                BigDecimal.ZERO, new BigDecimal("5000.00")
        );

        UserFinancialContextDto userWithoutSavings = new UserFinancialContextDto(
                new BigDecimal("100000.00"),
                new BigDecimal("30000.00"),
                new BigDecimal("20000.00"),
                null, // Savings not specified
                new BigDecimal("30.00")
        );

        SingleAffordabilityResponseDto response = service.evaluateProperty(prop, userWithoutSavings);

        assertNotNull(response);
        assertEquals("UNAVAILABLE", response.getMoveInAffordabilityStatus());
        assertNull(response.getMoveInDrainPercentage());
        assertNull(response.getRemainingSavingsAfterMoveIn());
        assertNull(response.getPostMoveInEmergencyRunwayMonths());
        assertEquals("MODERATE", response.getMonthlyAffordabilityStatus());
        assertEquals("RECOMMENDED", response.getOverallVerdict());
        assertTrue(response.getMoveInStatusSummary().contains("Liquid savings was not specified"));
    }

    @Test
    @DisplayName("Handles zero liquid savings cleanly as INSUFFICIENT_FUNDS")
    void testEvaluatePropertyWithZeroSavings() {
        PropertyFinancialProfileDto prop = new PropertyFinancialProfileDto(
                "prop-zero-savings", "Standard Apartment", "Koramangala",
                new BigDecimal("25000.00"), new BigDecimal("2000.00"),
                new BigDecimal("2000.00"), new BigDecimal("1000.00"),
                BigDecimal.ZERO, new BigDecimal("50000.00"),
                BigDecimal.ZERO, new BigDecimal("5000.00")
        );

        UserFinancialContextDto userWithZeroSavings = new UserFinancialContextDto(
                new BigDecimal("100000.00"),
                new BigDecimal("30000.00"),
                new BigDecimal("20000.00"),
                BigDecimal.ZERO, // 0 savings
                new BigDecimal("30.00")
        );

        SingleAffordabilityResponseDto response = service.evaluateProperty(prop, userWithZeroSavings);

        assertNotNull(response);
        assertEquals("INSUFFICIENT_FUNDS", response.getMoveInAffordabilityStatus());
        assertEquals(new BigDecimal("100.0"), response.getMoveInDrainPercentage());
        assertEquals(new BigDecimal("-80000.00"), response.getRemainingSavingsAfterMoveIn());
        assertEquals(new BigDecimal("0.0"), response.getPostMoveInEmergencyRunwayMonths());
        assertEquals("HIGH_RISK", response.getOverallVerdict());
    }

    @Test
    @DisplayName("Handles extreme rent consuming 80% of income as SEVERE_BURDEN and HIGH_RISK")
    void testExtremeRentRatioAffordability() {
        PropertyFinancialProfileDto extremeProp = new PropertyFinancialProfileDto(
                "prop-extreme", "Ultra Luxury Villa", "Lavelle Road",
                new BigDecimal("80000.00"), new BigDecimal("10000.00"),
                new BigDecimal("5000.00"), new BigDecimal("2000.00"),
                BigDecimal.ZERO, new BigDecimal("240000.00"),
                new BigDecimal("40000.00"), new BigDecimal("15000.00")
        );

        UserFinancialContextDto regularUser = new UserFinancialContextDto(
                new BigDecimal("100000.00"),
                new BigDecimal("20000.00"),
                new BigDecimal("10000.00"),
                new BigDecimal("500000.00"),
                new BigDecimal("30.00")
        );

        SingleAffordabilityResponseDto response = service.evaluateProperty(extremeProp, regularUser);

        assertNotNull(response);
        assertEquals("SEVERE_BURDEN", response.getMonthlyAffordabilityStatus());
        assertEquals("HIGH_RISK", response.getOverallVerdict());
        assertEquals(new BigDecimal("97.0"), response.getHousingCostRatio());
    }

    @Test
    @DisplayName("Rejects sub-0.005 currency inputs and handles mixed sub-cent rounding and 0.005 consistently")
    void testSubCentIncomePrecisionEdgeCases() {
        PropertyFinancialProfileDto roundedUpRentProp = new PropertyFinancialProfileDto(
                "prop-006", "Rent 0.006 Unit", "Whitefield",
                new BigDecimal("0.006"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
        );

        // Mixed sub-cent (income=0.004, rent=0.006): must reject instead of producing 250% ratio
        UserFinancialContextDto subHalfCentUser = new UserFinancialContextDto(
                new BigDecimal("0.004"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("30.00")
        );
        assertThrows(InvalidFinancialInputException.class, () -> service.evaluateProperty(roundedUpRentProp, subHalfCentUser));

        // Sub-0.005 rent with valid income must also reject
        PropertyFinancialProfileDto subHalfCentRentProp = new PropertyFinancialProfileDto(
                "prop-004", "Rent 0.004 Unit", "Whitefield",
                new BigDecimal("0.004"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
        );
        UserFinancialContextDto validTinyUser = new UserFinancialContextDto(
                new BigDecimal("0.006"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("30.00")
        );
        assertThrows(InvalidFinancialInputException.class, () -> service.evaluateProperty(subHalfCentRentProp, validTinyUser));

        // Both income and rent at 0.005 round consistently to 0.01 -> 100.0%
        PropertyFinancialProfileDto halfCentRentProp = new PropertyFinancialProfileDto(
                "prop-005", "Rent 0.005 Unit", "Whitefield",
                new BigDecimal("0.005"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
        );
        UserFinancialContextDto exactHalfCentUser = new UserFinancialContextDto(
                new BigDecimal("0.005"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("30.00")
        );
        SingleAffordabilityResponseDto halfResp = assertDoesNotThrow(() -> service.evaluateProperty(halfCentRentProp, exactHalfCentUser));
        assertEquals(new BigDecimal("0.01"), halfResp.getTotalMonthlyHousingOutflow());
        assertEquals(new BigDecimal("100.0"), halfResp.getRentToIncomeRatio());
        assertEquals(new BigDecimal("100.0"), halfResp.getHousingCostRatio());
        assertEquals(new BigDecimal("0.00"), halfResp.getRemainingDisposableCash());

        // Different sub-cent values above 0.005 (both 0.006 -> 0.01) remain consistent
        SingleAffordabilityResponseDto roundedPairResp = assertDoesNotThrow(() -> service.evaluateProperty(roundedUpRentProp, validTinyUser));
        assertEquals(new BigDecimal("100.0"), roundedPairResp.getRentToIncomeRatio());

        // Zero and negative remain rejected
        UserFinancialContextDto zeroUser = new UserFinancialContextDto(
                new BigDecimal("0.000"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("30.00")
        );
        assertThrows(InvalidFinancialInputException.class, () -> service.evaluateProperty(halfCentRentProp, zeroUser));

        UserFinancialContextDto negUser = new UserFinancialContextDto(
                new BigDecimal("-0.001"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("30.00")
        );
        assertThrows(InvalidFinancialInputException.class, () -> service.evaluateProperty(halfCentRentProp, negUser));
    }
}

