package com.rentfair.dto.finance;

import java.math.BigDecimal;

/**
 * Verified mathematical figures injected into the AI context for grounding
 * and returned to the client to transparently prove zero arithmetic hallucination.
 */
public class AdvisorCalculationReferencesDto {

    private BigDecimal monthlyIncome;
    private BigDecimal monthlyRent;
    private BigDecimal totalHousingOutflow;
    private BigDecimal nonHousingLivingExpenses;
    private BigDecimal totalMonthlyExpenses;
    private BigDecimal disposableIncome;
    private BigDecimal monthlySavingsCapacity;
    private BigDecimal rentToIncomeRatio;
    private BigDecimal housingCostToIncomeRatio;
    private BigDecimal totalMoveInCost;
    private BigDecimal remainingSavingsAfterMoveIn;
    private BigDecimal emergencyRunwayMonths;
    private String stressResilienceGrade;
    private BigDecimal compoundCrisisDisposableIncome;

    public AdvisorCalculationReferencesDto() {
    }

    public BigDecimal getMonthlyIncome() {
        return monthlyIncome;
    }

    public void setMonthlyIncome(BigDecimal monthlyIncome) {
        this.monthlyIncome = monthlyIncome;
    }

    public BigDecimal getMonthlyRent() {
        return monthlyRent;
    }

    public void setMonthlyRent(BigDecimal monthlyRent) {
        this.monthlyRent = monthlyRent;
    }

    public BigDecimal getTotalHousingOutflow() {
        return totalHousingOutflow;
    }

    public void setTotalHousingOutflow(BigDecimal totalHousingOutflow) {
        this.totalHousingOutflow = totalHousingOutflow;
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

    public BigDecimal getDisposableIncome() {
        return disposableIncome;
    }

    public void setDisposableIncome(BigDecimal disposableIncome) {
        this.disposableIncome = disposableIncome;
    }

    public BigDecimal getMonthlySavingsCapacity() {
        return monthlySavingsCapacity;
    }

    public void setMonthlySavingsCapacity(BigDecimal monthlySavingsCapacity) {
        this.monthlySavingsCapacity = monthlySavingsCapacity;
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

    public BigDecimal getTotalMoveInCost() {
        return totalMoveInCost;
    }

    public void setTotalMoveInCost(BigDecimal totalMoveInCost) {
        this.totalMoveInCost = totalMoveInCost;
    }

    public BigDecimal getRemainingSavingsAfterMoveIn() {
        return remainingSavingsAfterMoveIn;
    }

    public void setRemainingSavingsAfterMoveIn(BigDecimal remainingSavingsAfterMoveIn) {
        this.remainingSavingsAfterMoveIn = remainingSavingsAfterMoveIn;
    }

    public BigDecimal getEmergencyRunwayMonths() {
        return emergencyRunwayMonths;
    }

    public void setEmergencyRunwayMonths(BigDecimal emergencyRunwayMonths) {
        this.emergencyRunwayMonths = emergencyRunwayMonths;
    }

    public String getStressResilienceGrade() {
        return stressResilienceGrade;
    }

    public void setStressResilienceGrade(String stressResilienceGrade) {
        this.stressResilienceGrade = stressResilienceGrade;
    }

    public BigDecimal getCompoundCrisisDisposableIncome() {
        return compoundCrisisDisposableIncome;
    }

    public void setCompoundCrisisDisposableIncome(BigDecimal compoundCrisisDisposableIncome) {
        this.compoundCrisisDisposableIncome = compoundCrisisDisposableIncome;
    }
}
