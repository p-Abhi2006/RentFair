package com.rentfair.service;

import com.rentfair.dto.finance.HousingStressTestRequestDto;
import com.rentfair.dto.finance.HousingStressTestResponseDto;
import com.rentfair.dto.finance.PropertyFinancialProfileDto;
import com.rentfair.dto.finance.StressScenarioResultDto;
import com.rentfair.dto.finance.UserFinancialContextDto;
import com.rentfair.exception.InvalidFinancialInputException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Deterministic financial stress testing engine for RentFair 2.0.
 * Simulates adverse economic conditions (income loss, rent hikes, utility inflation, and compound crises)
 * exclusively using {@link BigDecimal} with explicit {@link RoundingMode#HALF_UP} arithmetic.
 */
@Service
public class HousingStressTestService {

    private static final BigDecimal HUNDRED = new BigDecimal("100.00");
    private static final BigDecimal ONE = BigDecimal.ONE.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal DEFAULT_INCOME_SHOCK_PCT = new BigDecimal("15.00");
    private static final BigDecimal DEFAULT_RENT_SHOCK_PCT = new BigDecimal("10.00");
    private static final BigDecimal DEFAULT_INFLATION_SHOCK_PCT = new BigDecimal("20.00");

    public HousingStressTestResponseDto executeStressTest(HousingStressTestRequestDto request) {
        validateRequest(request);

        PropertyFinancialProfileDto property = request.getProperty();
        UserFinancialContextDto userProfile = request.getUserProfile();

        BigDecimal incomeReductionPct = request.getCustomIncomeReductionPercentage() != null
                ? request.getCustomIncomeReductionPercentage().setScale(2, RoundingMode.HALF_UP)
                : DEFAULT_INCOME_SHOCK_PCT;

        BigDecimal rentEscalationPct = request.getCustomRentEscalationPercentage() != null
                ? request.getCustomRentEscalationPercentage().setScale(2, RoundingMode.HALF_UP)
                : DEFAULT_RENT_SHOCK_PCT;

        BigDecimal utilityCommuteInflationPct = request.getCustomUtilityCommuteInflationPercentage() != null
                ? request.getCustomUtilityCommuteInflationPercentage().setScale(2, RoundingMode.HALF_UP)
                : DEFAULT_INFLATION_SHOCK_PCT;

        // Base Financial Inputs
        BigDecimal baseIncome = userProfile.getMonthlyIncome().setScale(2, RoundingMode.HALF_UP);
        BigDecimal baseLivingExpenses = userProfile.getNonHousingLivingExpenses().setScale(2, RoundingMode.HALF_UP);
        BigDecimal monthlySavingsTarget = userProfile.getMonthlySavingsTarget().setScale(2, RoundingMode.HALF_UP);
        BigDecimal liquidSavings = userProfile.getCurrentSavings() != null
                ? userProfile.getCurrentSavings().setScale(2, RoundingMode.HALF_UP)
                : null;

        BigDecimal baseRent = property.getMonthlyRent().setScale(2, RoundingMode.HALF_UP);
        BigDecimal maintenance = property.getMaintenanceCharges().setScale(2, RoundingMode.HALF_UP);
        BigDecimal baseUtilities = property.getUtilityExpenses().setScale(2, RoundingMode.HALF_UP);
        BigDecimal baseCommute = property.getCommuteExpenses().setScale(2, RoundingMode.HALF_UP);
        BigDecimal otherHousing = property.getOtherHousingExpenses().setScale(2, RoundingMode.HALF_UP);

        // 1. Calculate Baseline Position (No Shock)
        StressScenarioResultDto baseline = computeScenario(
                "BASELINE",
                "Baseline Position",
                "Current proposed lease terms with zero adverse economic shocks.",
                "None (0.0%)",
                baseIncome,
                baseRent,
                maintenance,
                baseUtilities,
                baseCommute,
                otherHousing,
                baseLivingExpenses,
                monthlySavingsTarget,
                liquidSavings,
                null // no prior baseline to delta against
        );

        // 2. Scenario 1: Income Reduction (-15%)
        BigDecimal stressedIncome = baseIncome.multiply(HUNDRED.subtract(incomeReductionPct))
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);
        if (stressedIncome.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidFinancialInputException(
                    "Monthly income must remain at least 0.01 at currency precision after the configured "
                    + incomeReductionPct.stripTrailingZeros().toPlainString() + "% income reduction."
            );
        }
        StressScenarioResultDto incomeShock = computeScenario(
                "INCOME_SHOCK",
                incomeReductionPct.stripTrailingZeros().toPlainString() + "% Income Reduction",
                "Simulates reduction in net earnings due to variable compensation cuts, career transition, or client loss.",
                "Net Income -" + incomeReductionPct.stripTrailingZeros().toPlainString() + "%",
                stressedIncome,
                baseRent,
                maintenance,
                baseUtilities,
                baseCommute,
                otherHousing,
                baseLivingExpenses,
                monthlySavingsTarget,
                liquidSavings,
                baseline
        );

        // 3. Scenario 2: Rent Escalation (+10%)
        BigDecimal stressedRent = baseRent.multiply(HUNDRED.add(rentEscalationPct))
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);
        StressScenarioResultDto rentEscalation = computeScenario(
                "RENT_ESCALATION",
                rentEscalationPct.stripTrailingZeros().toPlainString() + "% Rent Escalation",
                "Simulates annual lease renewal escalation or landlord revision typical of high-demand urban corridors.",
                "Monthly Rent +" + rentEscalationPct.stripTrailingZeros().toPlainString() + "%",
                baseIncome,
                stressedRent,
                maintenance,
                baseUtilities,
                baseCommute,
                otherHousing,
                baseLivingExpenses,
                monthlySavingsTarget,
                liquidSavings,
                baseline
        );

        // 4. Scenario 3: Utility & Commute Inflation (+20%)
        BigDecimal stressedUtilities = baseUtilities.multiply(HUNDRED.add(utilityCommuteInflationPct))
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);
        BigDecimal stressedCommute = baseCommute.multiply(HUNDRED.add(utilityCommuteInflationPct))
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);
        StressScenarioResultDto expenseInflation = computeScenario(
                "EXPENSE_INFLATION",
                utilityCommuteInflationPct.stripTrailingZeros().toPlainString() + "% Utility & Commute Inflation",
                "Simulates seasonal energy surges, municipal tariff revisions, and transportation/cab price spikes.",
                "Utilities & Commute +" + utilityCommuteInflationPct.stripTrailingZeros().toPlainString() + "%",
                baseIncome,
                baseRent,
                maintenance,
                stressedUtilities,
                stressedCommute,
                otherHousing,
                baseLivingExpenses,
                monthlySavingsTarget,
                liquidSavings,
                baseline
        );

        // 5. Scenario 4: Compound Crisis (Combined All-Shock)
        StressScenarioResultDto compoundCrisis = computeScenario(
                "COMPOUND_CRISIS",
                "Combined Financial Crisis",
                "Simulates the simultaneous occurrence of income reduction, rent increase, and utility/commute inflation.",
                "Income -" + incomeReductionPct.stripTrailingZeros().toPlainString() + "%, Rent +"
                        + rentEscalationPct.stripTrailingZeros().toPlainString() + "%, Utilities +"
                        + utilityCommuteInflationPct.stripTrailingZeros().toPlainString() + "%",
                stressedIncome,
                stressedRent,
                maintenance,
                stressedUtilities,
                stressedCommute,
                otherHousing,
                baseLivingExpenses,
                monthlySavingsTarget,
                liquidSavings,
                baseline
        );

        // Synthesize Response
        HousingStressTestResponseDto response = new HousingStressTestResponseDto();
        response.setProperty(property);
        response.setUserProfile(userProfile);
        response.setBaselinePosition(baseline);
        response.setIncomeShockScenario(incomeShock);
        response.setRentEscalationScenario(rentEscalation);
        response.setExpenseInflationScenario(expenseInflation);
        response.setCompoundCrisisScenario(compoundCrisis);

        Map<String, StressScenarioResultDto> allScenarios = new LinkedHashMap<>();
        allScenarios.put("BASELINE", baseline);
        allScenarios.put("INCOME_SHOCK", incomeShock);
        allScenarios.put("RENT_ESCALATION", rentEscalation);
        allScenarios.put("EXPENSE_INFLATION", expenseInflation);
        allScenarios.put("COMPOUND_CRISIS", compoundCrisis);
        response.setAllScenarios(allScenarios);

        // Resilience Grading & Qualitative Analysis
        assignOverallResilience(response, baseline, incomeShock, rentEscalation, expenseInflation, compoundCrisis, liquidSavings);

        return response;
    }

    private StressScenarioResultDto computeScenario(
            String scenarioId,
            String scenarioName,
            String description,
            String shockApplied,
            BigDecimal income,
            BigDecimal rent,
            BigDecimal maintenance,
            BigDecimal utilities,
            BigDecimal commute,
            BigDecimal otherHousing,
            BigDecimal livingExpenses,
            BigDecimal savingsTarget,
            BigDecimal liquidSavings,
            StressScenarioResultDto baseline
    ) {
        StressScenarioResultDto result = new StressScenarioResultDto();
        result.setScenarioId(scenarioId);
        result.setScenarioName(scenarioName);
        result.setDescription(description);
        result.setShockApplied(shockApplied);

        result.setStressedMonthlyIncome(income);
        result.setStressedMonthlyRent(rent);

        BigDecimal utilityAndCommute = utilities.add(commute);
        result.setStressedUtilityAndCommuteExpenses(utilityAndCommute);

        BigDecimal totalHousingOutflow = rent.add(maintenance).add(utilityAndCommute).add(otherHousing);
        result.setStressedTotalHousingOutflow(totalHousingOutflow);

        result.setNonHousingLivingExpenses(livingExpenses);

        BigDecimal totalMonthlyExpenses = livingExpenses.add(totalHousingOutflow);
        result.setStressedTotalMonthlyExpenses(totalMonthlyExpenses);

        // Disposable Cash
        BigDecimal disposableIncome = income.subtract(totalMonthlyExpenses);
        result.setStressedDisposableIncome(disposableIncome);

        // Savings Capacity
        BigDecimal savingsCapacity = disposableIncome.compareTo(BigDecimal.ZERO) > 0
                ? disposableIncome
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        result.setStressedMonthlySavingsCapacity(savingsCapacity);

        boolean targetMet = savingsCapacity.compareTo(savingsTarget) >= 0;
        result.setSavingsTargetMet(targetMet);
        result.setSavingsShortfallOrSurplus(savingsCapacity.subtract(savingsTarget));

        // Deltas from Baseline
        if (baseline != null) {
            BigDecimal disposableDelta = disposableIncome.subtract(baseline.getStressedDisposableIncome());
            result.setDisposableIncomeDelta(disposableDelta);

            if (baseline.getStressedDisposableIncome().compareTo(BigDecimal.ZERO) != 0) {
                BigDecimal changePct = disposableDelta.multiply(HUNDRED)
                        .divide(baseline.getStressedDisposableIncome().abs(), 1, RoundingMode.HALF_UP);
                result.setDisposableIncomeChangePercentage(changePct);
            } else {
                result.setDisposableIncomeChangePercentage(BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP));
            }

            BigDecimal savingsDelta = savingsCapacity.subtract(baseline.getStressedMonthlySavingsCapacity());
            result.setSavingsCapacityDelta(savingsDelta);
        } else {
            result.setDisposableIncomeDelta(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            result.setDisposableIncomeChangePercentage(BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP));
            result.setSavingsCapacityDelta(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        }

        // Financial Ratios
        if (income.compareTo(BigDecimal.ZERO) > 0) {
            result.setRentToIncomeRatio(rent.multiply(HUNDRED).divide(income, 1, RoundingMode.HALF_UP));
            result.setHousingCostToIncomeRatio(totalHousingOutflow.multiply(HUNDRED).divide(income, 1, RoundingMode.HALF_UP));
            result.setTotalExpenseRatio(totalMonthlyExpenses.multiply(HUNDRED).divide(income, 1, RoundingMode.HALF_UP));
        } else {
            result.setRentToIncomeRatio(HUNDRED);
            result.setHousingCostToIncomeRatio(HUNDRED);
            result.setTotalExpenseRatio(HUNDRED);
        }

        // Affordability Status
        determineAffordabilityStatus(result, disposableIncome, result.getHousingCostToIncomeRatio(), targetMet);

        // Emergency Fund Runway (Strictly calculated when savings > 0 and expenses > 0)
        determineEmergencyRunway(result, liquidSavings, totalMonthlyExpenses);

        // Active Risk Indicators
        determineRiskIndicators(result, disposableIncome, result.getHousingCostToIncomeRatio(), totalMonthlyExpenses, income);

        return result;
    }

    private void determineAffordabilityStatus(
            StressScenarioResultDto result,
            BigDecimal disposableIncome,
            BigDecimal housingCostRatio,
            boolean targetMet
    ) {
        if (disposableIncome.compareTo(BigDecimal.ZERO) < 0 || housingCostRatio.compareTo(new BigDecimal("50.0")) > 0) {
            result.setAffordabilityStatus("SEVERE_BURDEN");
            result.setStatusSummary("Cash deficit or extreme housing burden: Monthly expenditures consume "
                    + result.getTotalExpenseRatio().toPlainString() + "% of earnings, causing ongoing capital depletion.");
        } else if (housingCostRatio.compareTo(new BigDecimal("40.0")) > 0 || !targetMet) {
            result.setAffordabilityStatus("STRETCHED");
            if (!targetMet) {
                result.setStatusSummary("Tight safety margin: Monthly savings target cannot be satisfied under this scenario.");
            } else {
                result.setStatusSummary("Elevated housing burden: Housing outflows consume "
                        + housingCostRatio.toPlainString() + "% of income.");
            }
        } else if (housingCostRatio.compareTo(new BigDecimal("30.0")) > 0) {
            result.setAffordabilityStatus("MODERATE");
            result.setStatusSummary("Acceptable tolerance: Housing costs absorb "
                    + housingCostRatio.toPlainString() + "% of income while preserving positive cash flow.");
        } else {
            result.setAffordabilityStatus("COMFORTABLE");
            result.setStatusSummary("High resilience: Housing absorbs "
                    + housingCostRatio.toPlainString() + "% of income, preserving strong discretionary buffers.");
        }
    }

    private void determineEmergencyRunway(
            StressScenarioResultDto result,
            BigDecimal liquidSavings,
            BigDecimal totalMonthlyExpenses
    ) {
        if (liquidSavings != null && liquidSavings.compareTo(BigDecimal.ZERO) > 0
                && totalMonthlyExpenses != null && totalMonthlyExpenses.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal runway = liquidSavings.divide(totalMonthlyExpenses, 1, RoundingMode.HALF_UP);
            result.setEmergencyFundRunwayMonths(runway);

            if (runway.compareTo(new BigDecimal("6.0")) >= 0) {
                result.setRunwayAssessment("HEALTHY");
            } else if (runway.compareTo(new BigDecimal("3.0")) >= 0) {
                result.setRunwayAssessment("ACCEPTABLE");
            } else if (runway.compareTo(new BigDecimal("1.5")) >= 0) {
                result.setRunwayAssessment("TIGHT");
            } else {
                result.setRunwayAssessment("CRITICAL");
            }
        } else if (liquidSavings != null && liquidSavings.compareTo(BigDecimal.ZERO) == 0) {
            result.setEmergencyFundRunwayMonths(null);
            result.setRunwayAssessment("DEPLETED");
        } else {
            result.setEmergencyFundRunwayMonths(null);
            result.setRunwayAssessment("UNAVAILABLE");
        }
    }

    private void determineRiskIndicators(
            StressScenarioResultDto result,
            BigDecimal disposableIncome,
            BigDecimal housingCostRatio,
            BigDecimal totalMonthlyExpenses,
            BigDecimal income
    ) {
        List<String> risks = new ArrayList<>();

        if (disposableIncome.compareTo(BigDecimal.ZERO) < 0) {
            risks.add("NEGATIVE_CASH_FLOW: Monthly expenditures exceed income by ₹"
                    + disposableIncome.abs().toPlainString());
        }

        if (housingCostRatio.compareTo(new BigDecimal("50.0")) > 0) {
            risks.add("CRITICAL_HOUSING_BURDEN: Housing alone consumes " + housingCostRatio.toPlainString()
                    + "% of income (>50% critical threshold)");
        } else if (housingCostRatio.compareTo(new BigDecimal("35.0")) > 0) {
            risks.add("ELEVATED_HOUSING_RATIO: Housing consumes " + housingCostRatio.toPlainString()
                    + "% of income (exceeds recommended 30% standard)");
        }

        if (result.getTotalExpenseRatio().compareTo(new BigDecimal("100.0")) > 0) {
            risks.add("INSOLVENCY_RISK: Total living expenses exceed 100% of income");
        }

        if (!result.isSavingsTargetMet()) {
            risks.add("SAVINGS_TARGET_MISSED: Monthly savings short by ₹"
                    + result.getSavingsShortfallOrSurplus().abs().toPlainString());
        }

        if (result.getEmergencyFundRunwayMonths() != null) {
            if (result.getEmergencyFundRunwayMonths().compareTo(new BigDecimal("2.0")) < 0) {
                risks.add("CRITICAL_RUNWAY: Liquid savings provide less than 2 months of post-shock living runway ("
                        + result.getEmergencyFundRunwayMonths().toPlainString() + " mos)");
            } else if (result.getEmergencyFundRunwayMonths().compareTo(new BigDecimal("3.5")) < 0) {
                risks.add("SHALLOW_RUNWAY: Emergency runway is below the 3.5 months baseline recommendation");
            }
        } else if ("DEPLETED".equals(result.getRunwayAssessment())) {
            risks.add("ZERO_EMERGENCY_RESERVES: Zero liquid reserves available to cushion financial disruption");
        }

        result.setActiveRiskIndicators(risks);
    }

    private void assignOverallResilience(
            HousingStressTestResponseDto response,
            StressScenarioResultDto baseline,
            StressScenarioResultDto incomeShock,
            StressScenarioResultDto rentEscalation,
            StressScenarioResultDto expenseInflation,
            StressScenarioResultDto compoundCrisis,
            BigDecimal liquidSavings
    ) {
        List<String> keyVulnerabilities = new ArrayList<>();
        List<String> mitigations = new ArrayList<>();

        boolean compoundDeficit = compoundCrisis.getStressedDisposableIncome().compareTo(BigDecimal.ZERO) < 0;
        boolean incomeShockDeficit = incomeShock.getStressedDisposableIncome().compareTo(BigDecimal.ZERO) < 0;
        boolean rentShockDeficit = rentEscalation.getStressedDisposableIncome().compareTo(BigDecimal.ZERO) < 0;

        BigDecimal compoundRunway = compoundCrisis.getEmergencyFundRunwayMonths();

        String grade;
        String summary;

        if (compoundDeficit || (compoundRunway != null && compoundRunway.compareTo(new BigDecimal("1.5")) < 0)) {
            grade = "CRITICAL_DEFICIT";
            summary = "High financial fragility. An economic shock or compound crisis forces negative cash flow and rapid capital depletion.";
            keyVulnerabilities.add("Compound economic disruption induces immediate monthly cash burn.");
            if (incomeShockDeficit) {
                keyVulnerabilities.add("A 15% income drop is fatal to cash solvency at this rent level.");
            }
            mitigations.add("Target properties with 15–20% lower base rent to establish a durable cash-flow safety buffer.");
            mitigations.add("Negotiate a rent cap clause or refuse leases with escalation clauses above 5%.");
            mitigations.add("Build a minimum 4–6 months liquid emergency runway before committing to this lease tier.");
        } else if (compoundCrisis.getHousingCostToIncomeRatio().compareTo(new BigDecimal("45.0")) > 0 || incomeShockDeficit || rentShockDeficit) {
            grade = "HIGH_RISK";
            summary = "Vulnerable cash-flow structure. While solvent in calm conditions, the lease leaves negligible margin for unforeseen expenses.";
            keyVulnerabilities.add("Housing absorbs over 45% of income during combined economic shocks.");
            keyVulnerabilities.add("Monthly savings targets collapse to near zero under stress scenarios.");
            mitigations.add("Cap discretionary non-housing expenses or trade off parking/clubhouse fees.");
            mitigations.add("Ensure at least 3 months of rent is maintained strictly as an untouched liquid buffer.");
        } else if (!compoundCrisis.isSavingsTargetMet() || (compoundRunway != null && compoundRunway.compareTo(new BigDecimal("4.0")) < 0)) {
            grade = "MODERATELY_VULNERABLE";
            summary = "Moderate resilience. The tenant remains cash-flow positive under all shocks, but long-term savings velocity is compromised.";
            keyVulnerabilities.add("Savings velocity drops by over 40% during simulated shocks.");
            mitigations.add("Review annual utility and commute subscriptions to optimize recurring monthly commitments.");
            mitigations.add("Negotiate a 2-year lease lock-in to eliminate the risk of early rent escalation.");
        } else {
            grade = "HIGHLY_RESILIENT";
            summary = "Robust financial fortitude. The tenant maintains positive cash flow, healthy savings, and durable emergency reserves across all simulated shocks.";
            mitigations.add("Proceed with lease execution with high confidence in financial durability.");
            mitigations.add("Maintain regular transfers into liquid emergency fund to preserve the 6+ months runway.");
        }

        response.setOverallResilienceGrade(grade);
        response.setResilienceSummary(summary);
        response.setPrimaryRiskFactors(keyVulnerabilities);
        response.setActionableRecommendations(mitigations);
    }

    private void validateRequest(HousingStressTestRequestDto request) {
        if (request == null) {
            throw new InvalidFinancialInputException("Stress test request payload cannot be null.");
        }
        if (request.getProperty() == null) {
            throw new InvalidFinancialInputException("Property financial profile is required.");
        }
        if (request.getUserProfile() == null) {
            throw new InvalidFinancialInputException("User financial profile is required.");
        }

        PropertyFinancialProfileDto prop = request.getProperty();
        if (prop.getMonthlyRent() == null || prop.getMonthlyRent().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidFinancialInputException("Monthly rent must be strictly greater than zero.");
        }
        if (prop.getMonthlyRent().setScale(2, RoundingMode.HALF_UP).compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidFinancialInputException("Monthly rent must be at least 0.01 after currency rounding.");
        }

        UserFinancialContextDto user = request.getUserProfile();
        if (user.getMonthlyIncome() == null || user.getMonthlyIncome().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidFinancialInputException("Monthly income must be strictly greater than zero.");
        }
        if (user.getMonthlyIncome().setScale(2, RoundingMode.HALF_UP).compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidFinancialInputException("Monthly income must be at least 0.01 after currency rounding.");
        }

        if (user.getNonHousingLivingExpenses() != null && user.getNonHousingLivingExpenses().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Living expenses cannot be negative.");
        }

        if (user.getCurrentSavings() != null && user.getCurrentSavings().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Current liquid savings cannot be negative.");
        }

        if (request.getCustomIncomeReductionPercentage() != null) {
            if (request.getCustomIncomeReductionPercentage().compareTo(BigDecimal.ZERO) < 0
                    || request.getCustomIncomeReductionPercentage().compareTo(new BigDecimal("90.0")) > 0) {
                throw new InvalidFinancialInputException("Custom income reduction must be between 0% and 90%.");
            }
        }

        if (request.getCustomRentEscalationPercentage() != null) {
            if (request.getCustomRentEscalationPercentage().compareTo(BigDecimal.ZERO) < 0
                    || request.getCustomRentEscalationPercentage().compareTo(new BigDecimal("100.0")) > 0) {
                throw new InvalidFinancialInputException("Custom rent escalation must be between 0% and 100%.");
            }
        }

        if (request.getCustomUtilityCommuteInflationPercentage() != null) {
            if (request.getCustomUtilityCommuteInflationPercentage().compareTo(BigDecimal.ZERO) < 0
                    || request.getCustomUtilityCommuteInflationPercentage().compareTo(new BigDecimal("100.0")) > 0) {
                throw new InvalidFinancialInputException("Custom utility/commute inflation must be between 0% and 100%.");
            }
        }
    }
}
