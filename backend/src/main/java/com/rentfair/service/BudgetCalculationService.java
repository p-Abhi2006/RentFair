package com.rentfair.service;

import com.rentfair.dto.finance.BudgetTierBreakdownDto;
import com.rentfair.dto.finance.HousingBudgetRequestDto;
import com.rentfair.dto.finance.HousingBudgetResponseDto;
import com.rentfair.exception.InvalidFinancialInputException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Core financial calculation service for RentFair 2.0.
 * Performs deterministic arithmetic exclusively using {@link BigDecimal} with explicit rounding.
 */
@Service
public class BudgetCalculationService {

    private static final BigDecimal HUNDRED = new BigDecimal("100.00");
    private static final BigDecimal MONTHS_IN_YEAR = new BigDecimal("12");

    public HousingBudgetResponseDto calculateBudget(HousingBudgetRequestDto request) {
        validateRequest(request);

        BigDecimal income = request.getMonthlyIncome().setScale(2, RoundingMode.HALF_UP);
        BigDecimal food = request.getFoodExpenses().setScale(2, RoundingMode.HALF_UP);
        BigDecimal transport = request.getTransportationExpenses().setScale(2, RoundingMode.HALF_UP);
        BigDecimal utilities = request.getUtilityExpenses().setScale(2, RoundingMode.HALF_UP);
        BigDecimal debt = request.getDebtObligations().setScale(2, RoundingMode.HALF_UP);
        BigDecimal other = request.getOtherExpenses().setScale(2, RoundingMode.HALF_UP);
        BigDecimal savingsTarget = request.getMonthlySavingsTarget().setScale(2, RoundingMode.HALF_UP);
        BigDecimal currentSavings = request.getCurrentSavings().setScale(2, RoundingMode.HALF_UP);
        BigDecimal customRatio = request.getCustomHousingRatioPercentage().setScale(2, RoundingMode.HALF_UP);

        // 1. Total Non-Housing Living Expenses
        BigDecimal totalLivingExpenses = food.add(transport).add(utilities).add(debt).add(other);

        // 2. Available Disposable Income Before Housing
        BigDecimal availableDisposableIncome = income.subtract(totalLivingExpenses);

        // 3. Recommended Housing Budget Calculations
        // Ratio Ceiling based on user's custom preference (default 30%)
        BigDecimal ratioHousingCeiling = income.multiply(customRatio)
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);

        // Cash flow ceiling respecting savings target
        BigDecimal cashFlowHousingCeiling = availableDisposableIncome.subtract(savingsTarget);

        BigDecimal recommendedHousingBudget;
        if (availableDisposableIncome.compareTo(BigDecimal.ZERO) <= 0) {
            recommendedHousingBudget = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        } else if (cashFlowHousingCeiling.compareTo(BigDecimal.ZERO) <= 0) {
            // Cannot save target and pay rent; budget capped at entire disposable income
            recommendedHousingBudget = availableDisposableIncome.min(ratioHousingCeiling);
        } else {
            recommendedHousingBudget = ratioHousingCeiling.min(cashFlowHousingCeiling);
        }
        if (recommendedHousingBudget.compareTo(BigDecimal.ZERO) < 0) {
            recommendedHousingBudget = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }

        // 4. Combined Monthly Expenses (Living Expenses + Housing)
        BigDecimal totalMonthlyExpenses = totalLivingExpenses.add(recommendedHousingBudget);

        // 5. Disposable Income & Savings After Housing
        BigDecimal disposableAfterHousing = income.subtract(totalMonthlyExpenses);
        BigDecimal estimatedMonthlySavings = disposableAfterHousing.max(BigDecimal.ZERO);
        BigDecimal estimatedAnnualSavings = estimatedMonthlySavings.multiply(MONTHS_IN_YEAR);
        BigDecimal savingsShortfallOrSurplus = estimatedMonthlySavings.subtract(savingsTarget);

        // 6. Ratios
        BigDecimal rentToIncomeRatio = recommendedHousingBudget.multiply(HUNDRED)
                .divide(income, 1, RoundingMode.HALF_UP);
        BigDecimal totalExpenseRatio = totalMonthlyExpenses.multiply(HUNDRED)
                .divide(income, 1, RoundingMode.HALF_UP);
        BigDecimal debtToIncomeRatio = debt.multiply(HUNDRED)
                .divide(income, 1, RoundingMode.HALF_UP);
        BigDecimal savingsRatio = estimatedMonthlySavings.multiply(HUNDRED)
                .divide(income, 1, RoundingMode.HALF_UP);

        // 7. Emergency Fund Runway
        BigDecimal emergencyFundMonths;
        if (totalMonthlyExpenses.compareTo(BigDecimal.ZERO) > 0) {
            emergencyFundMonths = currentSavings.divide(totalMonthlyExpenses, 1, RoundingMode.HALF_UP);
        } else {
            emergencyFundMonths = BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
        }

        // 8. Tiers Comparison (Conservative 25%, Standard 30%, Stretched 35%, Custom)
        List<BudgetTierBreakdownDto> tiers = calculateTiers(income, availableDisposableIncome, customRatio);

        // 9. Categorical Breakdown Map for Charts
        Map<String, HousingBudgetResponseDto.ExpenseBreakdownItem> breakdown = new LinkedHashMap<>();
        breakdown.put("Food & Groceries", createBreakdownItem(food, income));
        breakdown.put("Transportation", createBreakdownItem(transport, income));
        breakdown.put("Utilities & Bills", createBreakdownItem(utilities, income));
        breakdown.put("Debt & EMIs", createBreakdownItem(debt, income));
        breakdown.put("Other Lifestyle", createBreakdownItem(other, income));
        breakdown.put("Recommended Housing", createBreakdownItem(recommendedHousingBudget, income));
        breakdown.put("Estimated Savings", createBreakdownItem(estimatedMonthlySavings, income));

        // 10. Health Status & Actionable Insights
        String healthStatus;
        String healthSummary;
        List<String> insights = new ArrayList<>();

        if (availableDisposableIncome.compareTo(BigDecimal.ZERO) <= 0) {
            healthStatus = "DEFICIT";
            healthSummary = "Your non-housing living expenses exceed your net monthly income. You currently have zero capacity for rental housing without taking on debt.";
            insights.add("Critical: Existing living costs (₹" + totalLivingExpenses.toPlainString() + ") exceed take-home pay by ₹" + totalLivingExpenses.subtract(income).toPlainString() + ".");
            insights.add("Action: Reduce high non-housing expenses or debt EMIs before committing to a lease.");
        } else if (totalExpenseRatio.compareTo(new BigDecimal("90.0")) > 0 || disposableAfterHousing.compareTo(BigDecimal.ZERO) <= 0) {
            healthStatus = "STRETCHED";
            healthSummary = "Your budget is under significant strain. Renting at standard market prices will severely limit emergency resilience and savings.";
            insights.add("Caution: Total expenses consume " + totalExpenseRatio.toPlainString() + "% of monthly income, leaving little safety margin.");
            if (savingsShortfallOrSurplus.compareTo(BigDecimal.ZERO) < 0) {
                insights.add("Savings shortfall: You will miss your monthly savings target by ₹" + savingsShortfallOrSurplus.abs().toPlainString() + ".");
            }
        } else if (totalExpenseRatio.compareTo(new BigDecimal("75.0")) > 0) {
            healthStatus = "BALANCED";
            healthSummary = "Your housing and living expenses are sustainable, though disciplined spending is necessary to build wealth.";
            insights.add("Your recommended housing allocation is ₹" + recommendedHousingBudget.toPlainString() + "/month (" + rentToIncomeRatio.toPlainString() + "% of income).");
            if (savingsShortfallOrSurplus.compareTo(BigDecimal.ZERO) >= 0 && savingsTarget.compareTo(BigDecimal.ZERO) > 0) {
                insights.add("Savings on track: You can comfortably meet your target of ₹" + savingsTarget.toPlainString() + "/month.");
            }
        } else {
            healthStatus = "HEALTHY";
            healthSummary = "Excellent financial cushion. Your low non-housing overhead provides strong flexibility for housing choices and savings growth.";
            insights.add("Strong positioning: Total expenses are limited to " + totalExpenseRatio.toPlainString() + "% of income.");
            insights.add("Recommended maximum rent: ₹" + recommendedHousingBudget.toPlainString() + "/month maintains full financial freedom.");
        }

        // Additional Debt Warning
        if (debtToIncomeRatio.compareTo(new BigDecimal("20.0")) > 0) {
            insights.add("Debt notice: Non-housing debt payments consume " + debtToIncomeRatio.toPlainString() + "% of income (recommended ceiling is 15-20%).");
        }

        // Emergency Runway Guidance
        if (emergencyFundMonths.compareTo(new BigDecimal("3.0")) < 0) {
            insights.add("Reserve notice: Your current liquid savings provide only " + emergencyFundMonths.toPlainString() + " months of runway (target: 3 to 6 months).");
        } else {
            insights.add("Emergency buffer: Current savings cover " + emergencyFundMonths.toPlainString() + " months of projected total expenses.");
        }

        // Assemble DTO
        HousingBudgetResponseDto response = new HousingBudgetResponseDto();
        response.setMonthlyIncome(income);
        response.setTotalLivingExpenses(totalLivingExpenses);
        response.setAvailableDisposableIncome(availableDisposableIncome);
        response.setRecommendedHousingBudget(recommendedHousingBudget);
        response.setTotalMonthlyExpenses(totalMonthlyExpenses);
        response.setDisposableIncomeAfterHousing(disposableAfterHousing);
        response.setEstimatedMonthlySavings(estimatedMonthlySavings);
        response.setEstimatedAnnualSavings(estimatedAnnualSavings);
        response.setMonthlySavingsTarget(savingsTarget);
        response.setSavingsTargetShortfallOrSurplus(savingsShortfallOrSurplus);
        response.setRentToIncomeRatio(rentToIncomeRatio);
        response.setTotalExpenseRatio(totalExpenseRatio);
        response.setDebtToIncomeRatio(debtToIncomeRatio);
        response.setSavingsRatio(savingsRatio);
        response.setCurrentSavings(currentSavings);
        response.setEmergencyFundMonths(emergencyFundMonths);
        response.setBudgetHealthStatus(healthStatus);
        response.setHealthSummary(healthSummary);
        response.setTiers(tiers);
        response.setExpenseCategoryBreakdown(breakdown);
        response.setActionableInsights(insights);

        return response;
    }

    private List<BudgetTierBreakdownDto> calculateTiers(BigDecimal income, BigDecimal disposable, BigDecimal customRatio) {
        List<BudgetTierBreakdownDto> tiers = new ArrayList<>();

        // 1. Conservative (25%)
        BigDecimal conservativePct = new BigDecimal("25.00");
        BigDecimal conservativeMax = income.multiply(conservativePct).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        BigDecimal conservativeSavings = disposable.subtract(conservativeMax).max(BigDecimal.ZERO);
        tiers.add(new BudgetTierBreakdownDto(
                "Conservative (25%)",
                conservativePct,
                conservativeMax,
                conservativeSavings,
                "Leaves maximum buffer for aggressive savings, investing, and discretionary lifestyle."
        ));

        // 2. Standard (30%)
        BigDecimal standardPct = new BigDecimal("30.00");
        BigDecimal standardMax = income.multiply(standardPct).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        BigDecimal standardSavings = disposable.subtract(standardMax).max(BigDecimal.ZERO);
        tiers.add(new BudgetTierBreakdownDto(
                "Balanced (30%)",
                standardPct,
                standardMax,
                standardSavings,
                "The classic housing affordability benchmark balancing comfort with sustainable savings."
        ));

        // 3. Stretched (35%)
        BigDecimal stretchedPct = new BigDecimal("35.00");
        BigDecimal stretchedMax = income.multiply(stretchedPct).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        BigDecimal stretchedSavings = disposable.subtract(stretchedMax).max(BigDecimal.ZERO);
        tiers.add(new BudgetTierBreakdownDto(
                "Stretched (35%)",
                stretchedPct,
                stretchedMax,
                stretchedSavings,
                "Suitable for premium localities or shorter commutes, but requires tighter discretionary spending."
        ));

        // 4. Custom Ratio (if distinct from the three above)
        if (customRatio.compareTo(conservativePct) != 0 &&
                customRatio.compareTo(standardPct) != 0 &&
                customRatio.compareTo(stretchedPct) != 0) {
            BigDecimal customMax = income.multiply(customRatio).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            BigDecimal customSavings = disposable.subtract(customMax).max(BigDecimal.ZERO);
            tiers.add(new BudgetTierBreakdownDto(
                    "Custom (" + customRatio.toPlainString() + "%)",
                    customRatio,
                    customMax,
                    customSavings,
                    "Configured target threshold reflecting your personal housing preference."
            ));
        }

        return tiers;
    }

    private HousingBudgetResponseDto.ExpenseBreakdownItem createBreakdownItem(BigDecimal amount, BigDecimal income) {
        BigDecimal pct = amount.multiply(HUNDRED).divide(income, 1, RoundingMode.HALF_UP);
        return new HousingBudgetResponseDto.ExpenseBreakdownItem(amount, pct);
    }

    private void validateRequest(HousingBudgetRequestDto request) {
        if (request == null) {
            throw new InvalidFinancialInputException("Budget request payload cannot be null.");
        }
        if (request.getMonthlyIncome() == null || request.getMonthlyIncome().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidFinancialInputException("Monthly income must be strictly greater than zero.");
        }
        if (request.getMonthlyIncome().setScale(2, RoundingMode.HALF_UP).compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidFinancialInputException("Monthly income must be at least 0.01 after currency rounding.");
        }
        if (request.getFoodExpenses().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Food expenses cannot be negative.");
        }
        if (request.getTransportationExpenses().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Transportation expenses cannot be negative.");
        }
        if (request.getUtilityExpenses().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Utility expenses cannot be negative.");
        }
        if (request.getDebtObligations().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Debt obligations cannot be negative.");
        }
        if (request.getOtherExpenses().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Other expenses cannot be negative.");
        }
        if (request.getCurrentSavings().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Current savings cannot be negative.");
        }
        if (request.getMonthlySavingsTarget().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Monthly savings target cannot be negative.");
        }
        if (request.getCustomHousingRatioPercentage().compareTo(new BigDecimal("10.00")) < 0 ||
                request.getCustomHousingRatioPercentage().compareTo(new BigDecimal("60.00")) > 0) {
            throw new InvalidFinancialInputException("Custom housing ratio must be between 10% and 60%.");
        }
    }
}

