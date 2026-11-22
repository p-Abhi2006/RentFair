package com.rentfair.dto.finance;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * Encapsulates the user's monthly income, expenses, and savings goals for budget calculation.
 */
public class HousingBudgetRequestDto {

    @NotNull(message = "Monthly income is required.")
    @DecimalMin(value = "1.00", message = "Monthly income must be greater than zero.")
    private BigDecimal monthlyIncome;

    @DecimalMin(value = "0.00", message = "Food expenses cannot be negative.")
    private BigDecimal foodExpenses = BigDecimal.ZERO;

    @DecimalMin(value = "0.00", message = "Transportation expenses cannot be negative.")
    private BigDecimal transportationExpenses = BigDecimal.ZERO;

    @DecimalMin(value = "0.00", message = "Utility expenses cannot be negative.")
    private BigDecimal utilityExpenses = BigDecimal.ZERO;

    @DecimalMin(value = "0.00", message = "Debt obligations cannot be negative.")
    private BigDecimal debtObligations = BigDecimal.ZERO;

    @DecimalMin(value = "0.00", message = "Other living expenses cannot be negative.")
    private BigDecimal otherExpenses = BigDecimal.ZERO;

    @DecimalMin(value = "0.00", message = "Current liquid savings cannot be negative.")
    private BigDecimal currentSavings = BigDecimal.ZERO;

    @DecimalMin(value = "0.00", message = "Monthly savings target cannot be negative.")
    private BigDecimal monthlySavingsTarget = BigDecimal.ZERO;

    @DecimalMin(value = "10.00", message = "Custom housing ratio must be at least 10%.")
    @DecimalMax(value = "60.00", message = "Custom housing ratio cannot exceed 60%.")
    private BigDecimal customHousingRatioPercentage = new BigDecimal("30.00");

    public HousingBudgetRequestDto() {
    }

    public HousingBudgetRequestDto(BigDecimal monthlyIncome, BigDecimal foodExpenses,
                                  BigDecimal transportationExpenses, BigDecimal utilityExpenses,
                                  BigDecimal debtObligations, BigDecimal otherExpenses,
                                  BigDecimal currentSavings, BigDecimal monthlySavingsTarget,
                                  BigDecimal customHousingRatioPercentage) {
        this.monthlyIncome = monthlyIncome;
        if (foodExpenses != null) this.foodExpenses = foodExpenses;
        if (transportationExpenses != null) this.transportationExpenses = transportationExpenses;
        if (utilityExpenses != null) this.utilityExpenses = utilityExpenses;
        if (debtObligations != null) this.debtObligations = debtObligations;
        if (otherExpenses != null) this.otherExpenses = otherExpenses;
        if (currentSavings != null) this.currentSavings = currentSavings;
        if (monthlySavingsTarget != null) this.monthlySavingsTarget = monthlySavingsTarget;
        if (customHousingRatioPercentage != null) this.customHousingRatioPercentage = customHousingRatioPercentage;
    }

    public BigDecimal getMonthlyIncome() {
        return monthlyIncome;
    }

    public void setMonthlyIncome(BigDecimal monthlyIncome) {
        this.monthlyIncome = monthlyIncome;
    }

    public BigDecimal getFoodExpenses() {
        return foodExpenses != null ? foodExpenses : BigDecimal.ZERO;
    }

    public void setFoodExpenses(BigDecimal foodExpenses) {
        this.foodExpenses = foodExpenses != null ? foodExpenses : BigDecimal.ZERO;
    }

    public BigDecimal getTransportationExpenses() {
        return transportationExpenses != null ? transportationExpenses : BigDecimal.ZERO;
    }

    public void setTransportationExpenses(BigDecimal transportationExpenses) {
        this.transportationExpenses = transportationExpenses != null ? transportationExpenses : BigDecimal.ZERO;
    }

    public BigDecimal getUtilityExpenses() {
        return utilityExpenses != null ? utilityExpenses : BigDecimal.ZERO;
    }

    public void setUtilityExpenses(BigDecimal utilityExpenses) {
        this.utilityExpenses = utilityExpenses != null ? utilityExpenses : BigDecimal.ZERO;
    }

    public BigDecimal getDebtObligations() {
        return debtObligations != null ? debtObligations : BigDecimal.ZERO;
    }

    public void setDebtObligations(BigDecimal debtObligations) {
        this.debtObligations = debtObligations != null ? debtObligations : BigDecimal.ZERO;
    }

    public BigDecimal getOtherExpenses() {
        return otherExpenses != null ? otherExpenses : BigDecimal.ZERO;
    }

    public void setOtherExpenses(BigDecimal otherExpenses) {
        this.otherExpenses = otherExpenses != null ? otherExpenses : BigDecimal.ZERO;
    }

    public BigDecimal getCurrentSavings() {
        return currentSavings != null ? currentSavings : BigDecimal.ZERO;
    }

    public void setCurrentSavings(BigDecimal currentSavings) {
        this.currentSavings = currentSavings != null ? currentSavings : BigDecimal.ZERO;
    }

    public BigDecimal getMonthlySavingsTarget() {
        return monthlySavingsTarget != null ? monthlySavingsTarget : BigDecimal.ZERO;
    }

    public void setMonthlySavingsTarget(BigDecimal monthlySavingsTarget) {
        this.monthlySavingsTarget = monthlySavingsTarget != null ? monthlySavingsTarget : BigDecimal.ZERO;
    }

    public BigDecimal getCustomHousingRatioPercentage() {
        return customHousingRatioPercentage != null ? customHousingRatioPercentage : new BigDecimal("30.00");
    }

    public void setCustomHousingRatioPercentage(BigDecimal customHousingRatioPercentage) {
        this.customHousingRatioPercentage = customHousingRatioPercentage != null
                ? customHousingRatioPercentage
                : new BigDecimal("30.00");
    }
}

