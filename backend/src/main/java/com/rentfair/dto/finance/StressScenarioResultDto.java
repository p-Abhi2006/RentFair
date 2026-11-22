package com.rentfair.dto.finance;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Detailed financial outcome for a single stress testing scenario.
 * All monetary amounts and ratios are represented with {@link BigDecimal}.
 */
public class StressScenarioResultDto {

    private String scenarioId;
    private String scenarioName;
    private String description;
    private String shockApplied;

    // Stressed Financial Positions
    private BigDecimal stressedMonthlyIncome;
    private BigDecimal stressedMonthlyRent;
    private BigDecimal stressedUtilityAndCommuteExpenses;
    private BigDecimal stressedTotalHousingOutflow;
    private BigDecimal nonHousingLivingExpenses;
    private BigDecimal stressedTotalMonthlyExpenses;

    // Cash Flow & Delta Analytics
    private BigDecimal stressedDisposableIncome;
    private BigDecimal disposableIncomeDelta;
    private BigDecimal disposableIncomeChangePercentage;

    // Savings Capacity
    private BigDecimal stressedMonthlySavingsCapacity;
    private BigDecimal savingsCapacityDelta;
    private boolean savingsTargetMet;
    private BigDecimal savingsShortfallOrSurplus;

    // Financial Ratios
    private BigDecimal rentToIncomeRatio;
    private BigDecimal housingCostToIncomeRatio;
    private BigDecimal totalExpenseRatio;

    // Affordability Evaluation
    private String affordabilityStatus;
    private String statusSummary;

    // Emergency Runway
    private BigDecimal emergencyFundRunwayMonths;
    private String runwayAssessment;

    // Identified Risk Indicators
    private List<String> activeRiskIndicators = new ArrayList<>();

    public StressScenarioResultDto() {
    }

    public String getScenarioId() {
        return scenarioId;
    }

    public void setScenarioId(String scenarioId) {
        this.scenarioId = scenarioId;
    }

    public String getScenarioName() {
        return scenarioName;
    }

    public void setScenarioName(String scenarioName) {
        this.scenarioName = scenarioName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getShockApplied() {
        return shockApplied;
    }

    public void setShockApplied(String shockApplied) {
        this.shockApplied = shockApplied;
    }

    public BigDecimal getStressedMonthlyIncome() {
        return stressedMonthlyIncome;
    }

    public void setStressedMonthlyIncome(BigDecimal stressedMonthlyIncome) {
        this.stressedMonthlyIncome = stressedMonthlyIncome;
    }

    public BigDecimal getStressedMonthlyRent() {
        return stressedMonthlyRent;
    }

    public void setStressedMonthlyRent(BigDecimal stressedMonthlyRent) {
        this.stressedMonthlyRent = stressedMonthlyRent;
    }

    public BigDecimal getStressedUtilityAndCommuteExpenses() {
        return stressedUtilityAndCommuteExpenses;
    }

    public void setStressedUtilityAndCommuteExpenses(BigDecimal stressedUtilityAndCommuteExpenses) {
        this.stressedUtilityAndCommuteExpenses = stressedUtilityAndCommuteExpenses;
    }

    public BigDecimal getStressedTotalHousingOutflow() {
        return stressedTotalHousingOutflow;
    }

    public void setStressedTotalHousingOutflow(BigDecimal stressedTotalHousingOutflow) {
        this.stressedTotalHousingOutflow = stressedTotalHousingOutflow;
    }

    public BigDecimal getNonHousingLivingExpenses() {
        return nonHousingLivingExpenses;
    }

    public void setNonHousingLivingExpenses(BigDecimal nonHousingLivingExpenses) {
        this.nonHousingLivingExpenses = nonHousingLivingExpenses;
    }

    public BigDecimal getStressedTotalMonthlyExpenses() {
        return stressedTotalMonthlyExpenses;
    }

    public void setStressedTotalMonthlyExpenses(BigDecimal stressedTotalMonthlyExpenses) {
        this.stressedTotalMonthlyExpenses = stressedTotalMonthlyExpenses;
    }

    public BigDecimal getStressedDisposableIncome() {
        return stressedDisposableIncome;
    }

    public void setStressedDisposableIncome(BigDecimal stressedDisposableIncome) {
        this.stressedDisposableIncome = stressedDisposableIncome;
    }

    public BigDecimal getDisposableIncomeDelta() {
        return disposableIncomeDelta;
    }

    public void setDisposableIncomeDelta(BigDecimal disposableIncomeDelta) {
        this.disposableIncomeDelta = disposableIncomeDelta;
    }

    public BigDecimal getDisposableIncomeChangePercentage() {
        return disposableIncomeChangePercentage;
    }

    public void setDisposableIncomeChangePercentage(BigDecimal disposableIncomeChangePercentage) {
        this.disposableIncomeChangePercentage = disposableIncomeChangePercentage;
    }

    public BigDecimal getStressedMonthlySavingsCapacity() {
        return stressedMonthlySavingsCapacity;
    }

    public void setStressedMonthlySavingsCapacity(BigDecimal stressedMonthlySavingsCapacity) {
        this.stressedMonthlySavingsCapacity = stressedMonthlySavingsCapacity;
    }

    public BigDecimal getSavingsCapacityDelta() {
        return savingsCapacityDelta;
    }

    public void setSavingsCapacityDelta(BigDecimal savingsCapacityDelta) {
        this.savingsCapacityDelta = savingsCapacityDelta;
    }

    public boolean isSavingsTargetMet() {
        return savingsTargetMet;
    }

    public void setSavingsTargetMet(boolean savingsTargetMet) {
        this.savingsTargetMet = savingsTargetMet;
    }

    public BigDecimal getSavingsShortfallOrSurplus() {
        return savingsShortfallOrSurplus;
    }

    public void setSavingsShortfallOrSurplus(BigDecimal savingsShortfallOrSurplus) {
        this.savingsShortfallOrSurplus = savingsShortfallOrSurplus;
    }

    public BigDecimal getRentToIncomeRatio() {
        return rentToIncomeRatio;
    }

    public void setRentToIncomeRatio(BigDecimal rentToIncomeRatio) {
        this.rentToIncomeRatio = rentToIncomeRatio;
    }

    public BigDecimal getHousingCostToIncomeRatio() {
        return housingCostToIncomeRatio;
    }

    public void setHousingCostToIncomeRatio(BigDecimal housingCostToIncomeRatio) {
        this.housingCostToIncomeRatio = housingCostToIncomeRatio;
    }

    public BigDecimal getTotalExpenseRatio() {
        return totalExpenseRatio;
    }

    public void setTotalExpenseRatio(BigDecimal totalExpenseRatio) {
        this.totalExpenseRatio = totalExpenseRatio;
    }

    public String getAffordabilityStatus() {
        return affordabilityStatus;
    }

    public void setAffordabilityStatus(String affordabilityStatus) {
        this.affordabilityStatus = affordabilityStatus;
    }

    public String getStatusSummary() {
        return statusSummary;
    }

    public void setStatusSummary(String statusSummary) {
        this.statusSummary = statusSummary;
    }

    public BigDecimal getEmergencyFundRunwayMonths() {
        return emergencyFundRunwayMonths;
    }

    public void setEmergencyFundRunwayMonths(BigDecimal emergencyFundRunwayMonths) {
        this.emergencyFundRunwayMonths = emergencyFundRunwayMonths;
    }

    public String getRunwayAssessment() {
        return runwayAssessment;
    }

    public void setRunwayAssessment(String runwayAssessment) {
        this.runwayAssessment = runwayAssessment;
    }

    public List<String> getActiveRiskIndicators() {
        return activeRiskIndicators;
    }

    public void setActiveRiskIndicators(List<String> activeRiskIndicators) {
        this.activeRiskIndicators = activeRiskIndicators != null ? activeRiskIndicators : new ArrayList<>();
    }
}
