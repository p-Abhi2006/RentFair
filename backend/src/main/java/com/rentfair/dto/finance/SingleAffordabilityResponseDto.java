package com.rentfair.dto.finance;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Detailed affordability assessment for a single rental property across both
 * monthly recurring cash-flow and upfront move-in capital drain dimensions.
 */
public class SingleAffordabilityResponseDto {

    private PropertyFinancialProfileDto property;
    private UserFinancialContextDto userProfile;

    // --- Dimension 1: Monthly Recurring Housing Outflow ---
    private BigDecimal totalMonthlyHousingOutflow; // Rent + Maintenance + Utilities + Commute + Other
    private BigDecimal nonHousingLivingExpenses;
    private BigDecimal totalMonthlyExpenses; // Non-housing living + Monthly housing
    private BigDecimal remainingDisposableCash; // Income - Total monthly expenses
    private BigDecimal monthlySavingsTarget;
    private BigDecimal monthlySavingsDelta; // Remaining disposable - Savings target (surplus or shortfall)

    // Monthly Ratios (% of net income)
    private BigDecimal rentToIncomeRatio;
    private BigDecimal housingCostRatio; // Total Housing Outflow / Income
    private BigDecimal totalExpenseRatio; // Total Outflow / Income

    // Monthly Status: COMFORTABLE, MODERATE, STRETCHED, SEVERE_BURDEN
    private String monthlyAffordabilityStatus;
    private String monthlyStatusSummary;

    // --- Dimension 2: Upfront Move-In Capital Expenditure ---
    private BigDecimal securityDeposit;
    private BigDecimal firstMonthRent;
    private BigDecimal brokerageFee;
    private BigDecimal movingAndSetupCosts;
    private BigDecimal totalMoveInCost; // Deposit + 1st Month + Brokerage + Moving
    private BigDecimal currentLiquidSavings;
    private BigDecimal remainingSavingsAfterMoveIn;
    private BigDecimal moveInDrainPercentage; // Total move-in / Current savings * 100
    private BigDecimal postMoveInEmergencyRunwayMonths; // Remaining savings / Total Monthly Expenses

    // Move-in Status: WELL_FUNDED, MODERATE_DRAIN, HIGH_DRAIN, INSUFFICIENT_FUNDS
    private String moveInAffordabilityStatus;
    private String moveInStatusSummary;

    // --- Overall Verdict ---
    // RECOMMENDED, PROCEED_WITH_CAUTION, HIGH_RISK
    private String overallVerdict;
    private String verdictSummary;

    // Specific deterministic observations
    private List<String> actionableInsights = new ArrayList<>();

    public SingleAffordabilityResponseDto() {
    }

    public PropertyFinancialProfileDto getProperty() {
        return property;
    }

    public void setProperty(PropertyFinancialProfileDto property) {
        this.property = property;
    }

    public UserFinancialContextDto getUserProfile() {
        return userProfile;
    }

    public void setUserProfile(UserFinancialContextDto userProfile) {
        this.userProfile = userProfile;
    }

    public BigDecimal getTotalMonthlyHousingOutflow() {
        return totalMonthlyHousingOutflow;
    }

    public void setTotalMonthlyHousingOutflow(BigDecimal totalMonthlyHousingOutflow) {
        this.totalMonthlyHousingOutflow = totalMonthlyHousingOutflow;
    }

    public BigDecimal getNonHousingLivingExpenses() {
        return nonHousingLivingExpenses;
    }

    public void setNonHousingLivingExpenses(BigDecimal nonHousingLivingExpenses) {
        this.nonHousingLivingExpenses = nonHousingLivingExpenses;
    }

    public BigDecimal getTotalMonthlyExpenses() {
        return totalMonthlyExpenses;
    }

    public void setTotalMonthlyExpenses(BigDecimal totalMonthlyExpenses) {
        this.totalMonthlyExpenses = totalMonthlyExpenses;
    }

    public BigDecimal getRemainingDisposableCash() {
        return remainingDisposableCash;
    }

    public void setRemainingDisposableCash(BigDecimal remainingDisposableCash) {
        this.remainingDisposableCash = remainingDisposableCash;
    }

    public BigDecimal getMonthlySavingsTarget() {
        return monthlySavingsTarget;
    }

    public void setMonthlySavingsTarget(BigDecimal monthlySavingsTarget) {
        this.monthlySavingsTarget = monthlySavingsTarget;
    }

    public BigDecimal getMonthlySavingsDelta() {
        return monthlySavingsDelta;
    }

    public void setMonthlySavingsDelta(BigDecimal monthlySavingsDelta) {
        this.monthlySavingsDelta = monthlySavingsDelta;
    }

    public BigDecimal getRentToIncomeRatio() {
        return rentToIncomeRatio;
    }

    public void setRentToIncomeRatio(BigDecimal rentToIncomeRatio) {
        this.rentToIncomeRatio = rentToIncomeRatio;
    }

    public BigDecimal getHousingCostRatio() {
        return housingCostRatio;
    }

    public void setHousingCostRatio(BigDecimal housingCostRatio) {
        this.housingCostRatio = housingCostRatio;
    }

    public BigDecimal getTotalExpenseRatio() {
        return totalExpenseRatio;
    }

    public void setTotalExpenseRatio(BigDecimal totalExpenseRatio) {
        this.totalExpenseRatio = totalExpenseRatio;
    }

    public String getMonthlyAffordabilityStatus() {
        return monthlyAffordabilityStatus;
    }

    public void setMonthlyAffordabilityStatus(String monthlyAffordabilityStatus) {
        this.monthlyAffordabilityStatus = monthlyAffordabilityStatus;
    }

    public String getMonthlyStatusSummary() {
        return monthlyStatusSummary;
    }

    public void setMonthlyStatusSummary(String monthlyStatusSummary) {
        this.monthlyStatusSummary = monthlyStatusSummary;
    }

    public BigDecimal getSecurityDeposit() {
        return securityDeposit;
    }

    public void setSecurityDeposit(BigDecimal securityDeposit) {
        this.securityDeposit = securityDeposit;
    }

    public BigDecimal getFirstMonthRent() {
        return firstMonthRent;
    }

    public void setFirstMonthRent(BigDecimal firstMonthRent) {
        this.firstMonthRent = firstMonthRent;
    }

    public BigDecimal getBrokerageFee() {
        return brokerageFee;
    }

    public void setBrokerageFee(BigDecimal brokerageFee) {
        this.brokerageFee = brokerageFee;
    }

    public BigDecimal getMovingAndSetupCosts() {
        return movingAndSetupCosts;
    }

    public void setMovingAndSetupCosts(BigDecimal movingAndSetupCosts) {
        this.movingAndSetupCosts = movingAndSetupCosts;
    }

    public BigDecimal getTotalMoveInCost() {
        return totalMoveInCost;
    }

    public void setTotalMoveInCost(BigDecimal totalMoveInCost) {
        this.totalMoveInCost = totalMoveInCost;
    }

    public BigDecimal getCurrentLiquidSavings() {
        return currentLiquidSavings;
    }

    public void setCurrentLiquidSavings(BigDecimal currentLiquidSavings) {
        this.currentLiquidSavings = currentLiquidSavings;
    }

    public BigDecimal getRemainingSavingsAfterMoveIn() {
        return remainingSavingsAfterMoveIn;
    }

    public void setRemainingSavingsAfterMoveIn(BigDecimal remainingSavingsAfterMoveIn) {
        this.remainingSavingsAfterMoveIn = remainingSavingsAfterMoveIn;
    }

    public BigDecimal getMoveInDrainPercentage() {
        return moveInDrainPercentage;
    }

    public void setMoveInDrainPercentage(BigDecimal moveInDrainPercentage) {
        this.moveInDrainPercentage = moveInDrainPercentage;
    }

    public BigDecimal getPostMoveInEmergencyRunwayMonths() {
        return postMoveInEmergencyRunwayMonths;
    }

    public void setPostMoveInEmergencyRunwayMonths(BigDecimal postMoveInEmergencyRunwayMonths) {
        this.postMoveInEmergencyRunwayMonths = postMoveInEmergencyRunwayMonths;
    }

    public String getMoveInAffordabilityStatus() {
        return moveInAffordabilityStatus;
    }

    public void setMoveInAffordabilityStatus(String moveInAffordabilityStatus) {
        this.moveInAffordabilityStatus = moveInAffordabilityStatus;
    }

    public String getMoveInStatusSummary() {
        return moveInStatusSummary;
    }

    public void setMoveInStatusSummary(String moveInStatusSummary) {
        this.moveInStatusSummary = moveInStatusSummary;
    }

    public String getOverallVerdict() {
        return overallVerdict;
    }

    public void setOverallVerdict(String overallVerdict) {
        this.overallVerdict = overallVerdict;
    }

    public String getVerdictSummary() {
        return verdictSummary;
    }

    public void setVerdictSummary(String verdictSummary) {
        this.verdictSummary = verdictSummary;
    }

    public List<String> getActionableInsights() {
        return actionableInsights;
    }

    public void setActionableInsights(List<String> actionableInsights) {
        this.actionableInsights = actionableInsights;
    }
}
