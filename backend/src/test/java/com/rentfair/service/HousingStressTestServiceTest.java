package com.rentfair.service;

import com.rentfair.dto.finance.HousingStressTestRequestDto;
import com.rentfair.dto.finance.HousingStressTestResponseDto;
import com.rentfair.dto.finance.PropertyFinancialProfileDto;
import com.rentfair.dto.finance.StressScenarioResultDto;
import com.rentfair.dto.finance.UserFinancialContextDto;
import com.rentfair.exception.InvalidFinancialInputException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class HousingStressTestServiceTest {

    private HousingStressTestService service;

    @BeforeEach
    void setUp() {
        service = new HousingStressTestService();
    }

    private PropertyFinancialProfileDto createStandardProperty() {
        return new PropertyFinancialProfileDto(
                "prop-standard",
                "2 BHK Modern Apartment",
                "Whitefield",
                new BigDecimal("30000.00"), // Rent
                new BigDecimal("4000.00"),  // Maintenance
                new BigDecimal("3000.00"),  // Utilities
                new BigDecimal("2000.00"),  // Commute
                new BigDecimal("0.00"),     // Other
                new BigDecimal("90000.00"), // Deposit
                new BigDecimal("0.00"),     // Brokerage
                new BigDecimal("5000.00")   // Moving
        );
    }

    private UserFinancialContextDto createStandardUser() {
        return new UserFinancialContextDto(
                new BigDecimal("100000.00"), // Net Income
                new BigDecimal("30000.00"),  // Non-housing Living Expenses
                new BigDecimal("15000.00"),  // Monthly Savings Target
                new BigDecimal("250000.00"), // Liquid Savings
                new BigDecimal("30.00")
        );
    }

    @Test
    @DisplayName("Executes complete stress test with exact BigDecimal calculations across all scenarios")
    void testStandardStressTestCalculations() {
        HousingStressTestRequestDto request = new HousingStressTestRequestDto(
                createStandardProperty(),
                createStandardUser()
        );

        HousingStressTestResponseDto response = service.executeStressTest(request);

        assertNotNull(response);

        // 1. Baseline Position Verification
        StressScenarioResultDto baseline = response.getBaselinePosition();
        assertNotNull(baseline);
        assertEquals(new BigDecimal("100000.00"), baseline.getStressedMonthlyIncome());
        assertEquals(new BigDecimal("30000.00"), baseline.getStressedMonthlyRent());
        assertEquals(new BigDecimal("5000.00"), baseline.getStressedUtilityAndCommuteExpenses());
        // Housing: 30k + 4k + 5k = 39,000
        assertEquals(new BigDecimal("39000.00"), baseline.getStressedTotalHousingOutflow());
        // Total expenses: 30k living + 39k housing = 69,000
        assertEquals(new BigDecimal("69000.00"), baseline.getStressedTotalMonthlyExpenses());
        // Disposable: 100k - 69k = 31,000
        assertEquals(new BigDecimal("31000.00"), baseline.getStressedDisposableIncome());
        // Savings Target: 31k >= 15k -> true
        assertTrue(baseline.isSavingsTargetMet());
        assertEquals(new BigDecimal("16000.00"), baseline.getSavingsShortfallOrSurplus());
        // Runway: 250,000 / 69,000 = 3.6 months
        assertEquals(new BigDecimal("3.6"), baseline.getEmergencyFundRunwayMonths());
        assertEquals("ACCEPTABLE", baseline.getRunwayAssessment());
        assertEquals("MODERATE", baseline.getAffordabilityStatus());

        // 2. Scenario 1: Income Shock (-15%)
        StressScenarioResultDto incomeShock = response.getIncomeShockScenario();
        assertNotNull(incomeShock);
        // Stressed Income: 100k * 0.85 = 85,000.00
        assertEquals(new BigDecimal("85000.00"), incomeShock.getStressedMonthlyIncome());
        assertEquals(new BigDecimal("69000.00"), incomeShock.getStressedTotalMonthlyExpenses());
        // Stressed Disposable: 85k - 69k = 16,000.00
        assertEquals(new BigDecimal("16000.00"), incomeShock.getStressedDisposableIncome());
        // Delta from baseline: 16k - 31k = -15,000.00
        assertEquals(new BigDecimal("-15000.00"), incomeShock.getDisposableIncomeDelta());
        // Savings target: 16k >= 15k -> true (surplus 1,000)
        assertTrue(incomeShock.isSavingsTargetMet());
        assertEquals(new BigDecimal("1000.00"), incomeShock.getSavingsShortfallOrSurplus());
        // Housing Cost Ratio: 39,000 / 85,000 * 100 = 45.9%
        assertEquals(new BigDecimal("45.9"), incomeShock.getHousingCostToIncomeRatio());

        // 3. Scenario 2: Rent Escalation (+10%)
        StressScenarioResultDto rentShock = response.getRentEscalationScenario();
        assertNotNull(rentShock);
        // Stressed Rent: 30,000 * 1.10 = 33,000.00
        assertEquals(new BigDecimal("33000.00"), rentShock.getStressedMonthlyRent());
        // Stressed Housing: 33k + 4k + 5k = 42,000.00
        assertEquals(new BigDecimal("42000.00"), rentShock.getStressedTotalHousingOutflow());
        // Stressed Total Expenses: 30k + 42k = 72,000.00
        assertEquals(new BigDecimal("72000.00"), rentShock.getStressedTotalMonthlyExpenses());
        // Stressed Disposable: 100k - 72k = 28,000.00
        assertEquals(new BigDecimal("28000.00"), rentShock.getStressedDisposableIncome());
        // Delta from baseline: 28k - 31k = -3,000.00
        assertEquals(new BigDecimal("-3000.00"), rentShock.getDisposableIncomeDelta());
        // Runway: 250,000 / 72,000 = 3.5 months
        assertEquals(new BigDecimal("3.5"), rentShock.getEmergencyFundRunwayMonths());

        // 4. Scenario 3: Expense Inflation (+20%)
        StressScenarioResultDto expenseShock = response.getExpenseInflationScenario();
        assertNotNull(expenseShock);
        // Stressed Utilities: 3,000 * 1.20 = 3,600.00; Commute: 2,000 * 1.20 = 2,400.00 -> 6,000.00
        assertEquals(new BigDecimal("6000.00"), expenseShock.getStressedUtilityAndCommuteExpenses());
        // Stressed Housing: 30k + 4k + 6k = 40,000.00
        assertEquals(new BigDecimal("40000.00"), expenseShock.getStressedTotalHousingOutflow());
        // Stressed Total Expenses: 30k + 40k = 70,000.00
        assertEquals(new BigDecimal("70000.00"), expenseShock.getStressedTotalMonthlyExpenses());
        // Stressed Disposable: 100k - 70k = 30,000.00
        assertEquals(new BigDecimal("30000.00"), expenseShock.getStressedDisposableIncome());
        // Delta: 30k - 31k = -1,000.00
        assertEquals(new BigDecimal("-1000.00"), expenseShock.getDisposableIncomeDelta());

        // 5. Scenario 4: Compound Crisis (Combined)
        StressScenarioResultDto compound = response.getCompoundCrisisScenario();
        assertNotNull(compound);
        assertEquals(new BigDecimal("85000.00"), compound.getStressedMonthlyIncome());
        assertEquals(new BigDecimal("33000.00"), compound.getStressedMonthlyRent());
        assertEquals(new BigDecimal("6000.00"), compound.getStressedUtilityAndCommuteExpenses());
        // Stressed Housing: 33k + 4k + 6k = 43,000.00
        assertEquals(new BigDecimal("43000.00"), compound.getStressedTotalHousingOutflow());
        // Stressed Total: 30k + 43k = 73,000.00
        assertEquals(new BigDecimal("73000.00"), compound.getStressedTotalMonthlyExpenses());
        // Stressed Disposable: 85k - 73k = 12,000.00
        assertEquals(new BigDecimal("12000.00"), compound.getStressedDisposableIncome());
        // Delta: 12k - 31k = -19,000.00
        assertEquals(new BigDecimal("-19000.00"), compound.getDisposableIncomeDelta());
        // Target 15k is missed (12k < 15k)
        assertFalse(compound.isSavingsTargetMet());
        assertEquals(new BigDecimal("-3000.00"), compound.getSavingsShortfallOrSurplus());
        // Housing ratio: 43k / 85k * 100 = 50.6%
        assertEquals(new BigDecimal("50.6"), compound.getHousingCostToIncomeRatio());
        assertEquals("SEVERE_BURDEN", compound.getAffordabilityStatus());
        // Runway: 250k / 73k = 3.4 months
        assertEquals(new BigDecimal("3.4"), compound.getEmergencyFundRunwayMonths());

        // All scenarios map populated
        assertEquals(5, response.getAllScenarios().size());
        assertTrue(response.getAllScenarios().containsKey("BASELINE"));
        assertTrue(response.getAllScenarios().containsKey("COMPOUND_CRISIS"));
    }

    @Test
    @DisplayName("Detects critical deficit and negative cash flow under compound shock")
    void testNegativeCashFlowAndCriticalDeficit() {
        // High rent with tight income
        PropertyFinancialProfileDto property = new PropertyFinancialProfileDto(
                "prop-expensive",
                "Luxury 3 BHK",
                "Indiranagar",
                new BigDecimal("40000.00"),
                new BigDecimal("5000.00"),
                new BigDecimal("3000.00"),
                new BigDecimal("2000.00"),
                BigDecimal.ZERO,
                new BigDecimal("120000.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO
        );

        UserFinancialContextDto user = new UserFinancialContextDto(
                new BigDecimal("70000.00"),  // Income
                new BigDecimal("25000.00"),  // Living expenses
                new BigDecimal("10000.00"),  // Target
                new BigDecimal("100000.00"), // Low liquid savings: 1,00,000
                new BigDecimal("30.00")
        );

        HousingStressTestRequestDto request = new HousingStressTestRequestDto(property, user);
        HousingStressTestResponseDto response = service.executeStressTest(request);

        assertNotNull(response);
        assertEquals("CRITICAL_DEFICIT", response.getOverallResilienceGrade());

        StressScenarioResultDto compound = response.getCompoundCrisisScenario();
        // Stressed income: 70k * 0.85 = 59,500.00
        assertEquals(new BigDecimal("59500.00"), compound.getStressedMonthlyIncome());
        // Stressed rent: 40k * 1.10 = 44,000.00
        // Utilities: 5k * 1.20 = 6,000.00
        // Housing: 44k + 5k maint + 6k = 55,000.00
        // Total expenses: 25k living + 55k housing = 80,000.00
        // Disposable: 59,500 - 80,000 = -20,500.00 (Cash burn!)
        assertEquals(new BigDecimal("-20500.00"), compound.getStressedDisposableIncome());
        assertEquals(BigDecimal.ZERO.setScale(2), compound.getStressedMonthlySavingsCapacity());
        assertFalse(compound.isSavingsTargetMet());

        // Runway: 100k / 80k = 1.3 months (Critical runway!)
        assertEquals(new BigDecimal("1.3"), compound.getEmergencyFundRunwayMonths());
        assertEquals("CRITICAL", compound.getRunwayAssessment());

        // Negative cash flow risk indicator present
        assertTrue(compound.getActiveRiskIndicators().stream().anyMatch(r -> r.contains("NEGATIVE_CASH_FLOW")));
        assertTrue(compound.getActiveRiskIndicators().stream().anyMatch(r -> r.contains("CRITICAL_RUNWAY")));
    }

    @Test
    @DisplayName("Handles zero liquid savings safely without divide-by-zero errors")
    void testZeroLiquidSavingsRunwayCalculation() {
        PropertyFinancialProfileDto property = createStandardProperty();
        UserFinancialContextDto user = new UserFinancialContextDto(
                new BigDecimal("90000.00"),
                new BigDecimal("30000.00"),
                new BigDecimal("10000.00"),
                BigDecimal.ZERO, // 0 savings
                new BigDecimal("30.00")
        );

        HousingStressTestRequestDto request = new HousingStressTestRequestDto(property, user);
        HousingStressTestResponseDto response = service.executeStressTest(request);

        assertNotNull(response);
        StressScenarioResultDto baseline = response.getBaselinePosition();
        assertNull(baseline.getEmergencyFundRunwayMonths());
        assertEquals("DEPLETED", baseline.getRunwayAssessment());
        assertTrue(baseline.getActiveRiskIndicators().stream().anyMatch(r -> r.contains("ZERO_EMERGENCY_RESERVES")));
    }

    @Test
    @DisplayName("Handles null liquid savings safely with UNAVAILABLE runway assessment")
    void testNullLiquidSavingsRunwayCalculation() {
        PropertyFinancialProfileDto property = createStandardProperty();
        UserFinancialContextDto user = new UserFinancialContextDto(
                new BigDecimal("90000.00"),
                new BigDecimal("30000.00"),
                new BigDecimal("10000.00"),
                null, // null savings
                new BigDecimal("30.00")
        );

        HousingStressTestRequestDto request = new HousingStressTestRequestDto(property, user);
        HousingStressTestResponseDto response = service.executeStressTest(request);

        assertNotNull(response);
        StressScenarioResultDto baseline = response.getBaselinePosition();
        assertNull(baseline.getEmergencyFundRunwayMonths());
        assertEquals("UNAVAILABLE", baseline.getRunwayAssessment());
    }

    @Test
    @DisplayName("Customizes shock percentages properly")
    void testCustomShockPercentages() {
        PropertyFinancialProfileDto property = createStandardProperty();
        UserFinancialContextDto user = createStandardUser();

        HousingStressTestRequestDto request = new HousingStressTestRequestDto(
                property,
                user,
                new BigDecimal("25.00"), // 25% income drop
                new BigDecimal("15.00"), // 15% rent hike
                new BigDecimal("30.00")  // 30% inflation
        );

        HousingStressTestResponseDto response = service.executeStressTest(request);

        assertNotNull(response);

        // 25% income drop: 100k * 0.75 = 75,000.00
        assertEquals(new BigDecimal("75000.00"), response.getIncomeShockScenario().getStressedMonthlyIncome());
        assertTrue(response.getIncomeShockScenario().getScenarioName().contains("25%"));

        // 15% rent hike: 30,000 * 1.15 = 34,500.00
        assertEquals(new BigDecimal("34500.00"), response.getRentEscalationScenario().getStressedMonthlyRent());
        assertTrue(response.getRentEscalationScenario().getScenarioName().contains("15%"));

        // 30% utility inflation: (3000 + 2000) * 1.30 = 6,500.00
        assertEquals(new BigDecimal("6500.00"), response.getExpenseInflationScenario().getStressedUtilityAndCommuteExpenses());
        assertTrue(response.getExpenseInflationScenario().getScenarioName().contains("30%"));
    }

    @Test
    @DisplayName("Rejects null or invalid financial inputs with InvalidFinancialInputException")
    void testInputValidation() {
        // 1. Null request
        assertThrows(InvalidFinancialInputException.class, () -> service.executeStressTest(null));

        // 2. Null property
        assertThrows(InvalidFinancialInputException.class, () -> service.executeStressTest(
                new HousingStressTestRequestDto(null, createStandardUser())
        ));

        // 3. Null userProfile
        assertThrows(InvalidFinancialInputException.class, () -> service.executeStressTest(
                new HousingStressTestRequestDto(createStandardProperty(), null)
        ));

        // 4. Zero rent
        PropertyFinancialProfileDto zeroRentProp = createStandardProperty();
        zeroRentProp.setMonthlyRent(BigDecimal.ZERO);
        assertThrows(InvalidFinancialInputException.class, () -> service.executeStressTest(
                new HousingStressTestRequestDto(zeroRentProp, createStandardUser())
        ));

        // 5. Zero income
        UserFinancialContextDto zeroIncomeUser = createStandardUser();
        zeroIncomeUser.setMonthlyIncome(BigDecimal.ZERO);
        assertThrows(InvalidFinancialInputException.class, () -> service.executeStressTest(
                new HousingStressTestRequestDto(createStandardProperty(), zeroIncomeUser)
        ));

        // 6. Negative savings
        UserFinancialContextDto negativeSavingsUser = createStandardUser();
        negativeSavingsUser.setCurrentSavings(new BigDecimal("-100.00"));
        assertThrows(InvalidFinancialInputException.class, () -> service.executeStressTest(
                new HousingStressTestRequestDto(createStandardProperty(), negativeSavingsUser)
        ));

        // 7. Out of range shock (>90% income reduction)
        HousingStressTestRequestDto badShockRequest = new HousingStressTestRequestDto(
                createStandardProperty(),
                createStandardUser(),
                new BigDecimal("95.00"), // > 90%
                new BigDecimal("10.00"),
                new BigDecimal("20.00")
        );
        assertThrows(InvalidFinancialInputException.class, () -> service.executeStressTest(badShockRequest));
    }

    @Test
    @DisplayName("Rejects sub-0.005 inputs and shocks collapsing tiny income to zero while handling 0.005 deterministically")
    void testSubCentIncomePrecisionAndRoundingBoundaries() {
        PropertyFinancialProfileDto halfCentProp = new PropertyFinancialProfileDto(
                "prop-stress-005", "Unit 0.005", "Whitefield",
                new BigDecimal("0.005"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
        );

        // Income < 0.005 rejected consistently
        UserFinancialContextDto subHalfCentUser = new UserFinancialContextDto(
                new BigDecimal("0.004"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("30.00")
        );
        assertThrows(InvalidFinancialInputException.class, () -> service.executeStressTest(
                new HousingStressTestRequestDto(halfCentProp, subHalfCentUser)
        ));

        // Rent < 0.005 with valid income rejected consistently
        PropertyFinancialProfileDto subHalfCentProp = new PropertyFinancialProfileDto(
                "prop-stress-004", "Unit 0.004", "Whitefield",
                new BigDecimal("0.004"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
        );
        assertThrows(InvalidFinancialInputException.class, () -> service.executeStressTest(
                new HousingStressTestRequestDto(subHalfCentProp, createStandardUser())
        ));

        // Exactly 0.005 with default 15% shock rounds baseline and stressed income to 0.01 -> deterministic 100.0%
        UserFinancialContextDto exactHalfCentUser = new UserFinancialContextDto(
                new BigDecimal("0.005"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("30.00")
        );
        HousingStressTestResponseDto halfResp = assertDoesNotThrow(() -> service.executeStressTest(
                new HousingStressTestRequestDto(halfCentProp, exactHalfCentUser)
        ));
        assertEquals(new BigDecimal("0.01"), halfResp.getBaselinePosition().getStressedMonthlyIncome());
        assertEquals(new BigDecimal("0.01"), halfResp.getIncomeShockScenario().getStressedMonthlyIncome());
        assertEquals(new BigDecimal("100.0"), halfResp.getBaselinePosition().getRentToIncomeRatio());
        assertEquals(new BigDecimal("100.0"), halfResp.getIncomeShockScenario().getRentToIncomeRatio());

        // Severe shock (60%) reducing tiny 0.01 income to 0.00 at currency precision must reject cleanly
        HousingStressTestRequestDto zeroPostShockRequest = new HousingStressTestRequestDto(
                halfCentProp,
                exactHalfCentUser,
                new BigDecimal("60.00"),
                new BigDecimal("10.00"),
                new BigDecimal("20.00")
        );
        assertThrows(InvalidFinancialInputException.class, () -> service.executeStressTest(zeroPostShockRequest));

        // Zero and negative remain rejected
        UserFinancialContextDto negativeSubCent = new UserFinancialContextDto(
                new BigDecimal("-0.001"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("30.00")
        );
        assertThrows(InvalidFinancialInputException.class, () -> service.executeStressTest(
                new HousingStressTestRequestDto(halfCentProp, negativeSubCent)
        ));
    }
}
