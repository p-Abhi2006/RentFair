package com.rentfair.dto.finance;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Detailed output of the smart housing budget calculation.
 */
public class HousingBudgetResponseDto {

    private BigDecimal monthlyIncome;
    private BigDecimal totalLivingExpenses; // Non-housing living expenses
    private BigDecimal availableDisposableIncome; // Income - Living Expenses
    private BigDecimal recommendedHousingBudget; // Safe ceiling for rent + maintenance
    private BigDecimal totalMonthlyExpenses; // Living expenses + Recommended housing
    private BigDecimal disposableIncomeAfterHousing; // Remaining cash flow
    private BigDecimal estimatedMonthlySavings;
    private BigDecimal estimatedAnnualSavings;
    private BigDecimal monthlySavingsTarget;
    private BigDecimal savingsTargetShortfallOrSurplus; // positive = surplus, negative = shortfall

    // Ratios (percentages 0.0 - 100.0)
    private BigDecimal rentToIncomeRatio;
    private BigDecimal totalExpenseRatio;
    private BigDecimal debtToIncomeRatio;
    private BigDecimal savingsRatio;

    // Runway
    private BigDecimal currentSavings;
    private BigDecimal emergencyFundMonths;

    // Status: HEALTHY, BALANCED, STRETCHED, DEFICIT
    private String budgetHealthStatus;
    private String healthSummary;

    // Multi-tier comparisons
    private List<BudgetTierBreakdownDto> tiers = new ArrayList<>();

    // Percentage of income breakdowns for charts
    private Map<String, ExpenseBreakdownItem> expenseCategoryBreakdown = new HashMap<>();

    // Deterministic rule-based insights
    private List<String> actionableInsights = new ArrayList<>();

    public static class ExpenseBreakdownItem {
        private BigDecimal amount;
        private BigDecimal percentageOfIncome;

        public ExpenseBreakdownItem() {
        }

        public ExpenseBreakdownItem(BigDecimal amount, BigDecimal percentageOfIncome) {
            this.amount = amount;
            this.percentageOfIncome = percentageOfIncome;
        }

        public BigDecimal getAmount() {
            return amount;
        }

        public void setAmount(BigDecimal amount) {
            this.amount = amount;
        }

        public BigDecimal getPercentageOfIncome() {
            return percentageOfIncome;
        }

        public void setPercentageOfIncome(BigDecimal percentageOfIncome) {
            this.percentageOfIncome = percentageOfIncome;
        }
    }

    public HousingBudgetResponseDto() {
    }

    public BigDecimal getMonthlyIncome() {
        return monthlyIncome;
    }

    public void setMonthlyIncome(BigDecimal monthlyIncome) {
        this.monthlyIncome = monthlyIncome;
    }

    public BigDecimal getTotalLivingExpenses() {
        return totalLivingExpenses;
    }

    public void setTotalLivingExpenses(BigDecimal totalLivingExpenses) {
        this.totalLivingExpenses = totalLivingExpenses;
    }

    public BigDecimal getAvailableDisposableIncome() {
        return availableDisposableIncome;
    }

    public void setAvailableDisposableIncome(BigDecimal availableDisposableIncome) {
        this.availableDisposableIncome = availableDisposableIncome;
    }

    public BigDecimal getRecommendedHousingBudget() {
        return recommendedHousingBudget;
    }

    public void setRecommendedHousingBudget(BigDecimal recommendedHousingBudget) {
        this.recommendedHousingBudget = recommendedHousingBudget;
    }

    public BigDecimal getTotalMonthlyExpenses() {
        return totalMonthlyExpenses;
    }

    public void setTotalMonthlyExpenses(BigDecimal totalMonthlyExpenses) {
        this.totalMonthlyExpenses = totalMonthlyExpenses;
    }

    public BigDecimal getDisposableIncomeAfterHousing() {
        return disposableIncomeAfterHousing;
    }

    public void setDisposableIncomeAfterHousing(BigDecimal disposableIncomeAfterHousing) {
        this.disposableIncomeAfterHousing = disposableIncomeAfterHousing;
    }

    public BigDecimal getEstimatedMonthlySavings() {
        return estimatedMonthlySavings;
    }

    public void setEstimatedMonthlySavings(BigDecimal estimatedMonthlySavings) {
        this.estimatedMonthlySavings = estimatedMonthlySavings;
    }

    public BigDecimal getEstimatedAnnualSavings() {
        return estimatedAnnualSavings;
    }

    public void setEstimatedAnnualSavings(BigDecimal estimatedAnnualSavings) {
        this.estimatedAnnualSavings = estimatedAnnualSavings;
    }

    public BigDecimal getMonthlySavingsTarget() {
        return monthlySavingsTarget;
    }

    public void setMonthlySavingsTarget(BigDecimal monthlySavingsTarget) {
        this.monthlySavingsTarget = monthlySavingsTarget;
    }

    public BigDecimal getSavingsTargetShortfallOrSurplus() {
        return savingsTargetShortfallOrSurplus;
    }

    public void setSavingsTargetShortfallOrSurplus(BigDecimal savingsTargetShortfallOrSurplus) {
        this.savingsTargetShortfallOrSurplus = savingsTargetShortfallOrSurplus;
    }

    public BigDecimal getRentToIncomeRatio() {
        return rentToIncomeRatio;
    }

    public void setRentToIncomeRatio(BigDecimal rentToIncomeRatio) {
        this.rentToIncomeRatio = rentToIncomeRatio;
    }

    public BigDecimal getTotalExpenseRatio() {
        return totalExpenseRatio;
    }

    public void setTotalExpenseRatio(BigDecimal totalExpenseRatio) {
        this.totalExpenseRatio = totalExpenseRatio;
    }

    public BigDecimal getDebtToIncomeRatio() {
        return debtToIncomeRatio;
    }

    public void setDebtToIncomeRatio(BigDecimal debtToIncomeRatio) {
        this.debtToIncomeRatio = debtToIncomeRatio;
    }

    public BigDecimal getSavingsRatio() {
        return savingsRatio;
    }

    public void setSavingsRatio(BigDecimal savingsRatio) {
        this.savingsRatio = savingsRatio;
    }

    public BigDecimal getCurrentSavings() {
        return currentSavings;
    }

    public void setCurrentSavings(BigDecimal currentSavings) {
        this.currentSavings = currentSavings;
    }

    public BigDecimal getEmergencyFundMonths() {
        return emergencyFundMonths;
    }

    public void setEmergencyFundMonths(BigDecimal emergencyFundMonths) {
        this.emergencyFundMonths = emergencyFundMonths;
    }

    public String getBudgetHealthStatus() {
        return budgetHealthStatus;
    }

    public void setBudgetHealthStatus(String budgetHealthStatus) {
        this.budgetHealthStatus = budgetHealthStatus;
    }

    public String getHealthSummary() {
        return healthSummary;
    }

    public void setHealthSummary(String healthSummary) {
        this.healthSummary = healthSummary;
    }

    public List<BudgetTierBreakdownDto> getTiers() {
        return tiers;
    }

    public void setTiers(List<BudgetTierBreakdownDto> tiers) {
        this.tiers = tiers;
    }

    public Map<String, ExpenseBreakdownItem> getExpenseCategoryBreakdown() {
        return expenseCategoryBreakdown;
    }

    public void setExpenseCategoryBreakdown(Map<String, ExpenseBreakdownItem> expenseCategoryBreakdown) {
        this.expenseCategoryBreakdown = expenseCategoryBreakdown;
    }

    public List<String> getActionableInsights() {
        return actionableInsights;
    }

    public void setActionableInsights(List<String> actionableInsights) {
        this.actionableInsights = actionableInsights;
    }
}

