package com.rentfair.dto.finance;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * User's personal financial context required for affordability analysis.
 */
public class UserFinancialContextDto {

    @NotNull(message = "Monthly income is required.")
    @DecimalMin(value = "1.00", message = "Monthly income must be strictly greater than zero.")
    private BigDecimal monthlyIncome;

    @DecimalMin(value = "0.00", message = "Non-housing living expenses cannot be negative.")
    private BigDecimal nonHousingLivingExpenses = BigDecimal.ZERO;

    @DecimalMin(value = "0.00", message = "Monthly savings target cannot be negative.")
    private BigDecimal monthlySavingsTarget = BigDecimal.ZERO;

    @DecimalMin(value = "0.00", message = "Current liquid savings cannot be negative.")
    private BigDecimal currentSavings;

    @DecimalMin(value = "10.00", message = "Custom housing ratio must be at least 10%.")
    private BigDecimal customHousingRatioPercentage = new BigDecimal("30.00");

    public UserFinancialContextDto() {
    }

    public UserFinancialContextDto(BigDecimal monthlyIncome, BigDecimal nonHousingLivingExpenses,
                                  BigDecimal monthlySavingsTarget, BigDecimal currentSavings,
                                  BigDecimal customHousingRatioPercentage) {
        this.monthlyIncome = monthlyIncome;
        if (nonHousingLivingExpenses != null) this.nonHousingLivingExpenses = nonHousingLivingExpenses;
        if (monthlySavingsTarget != null) this.monthlySavingsTarget = monthlySavingsTarget;
        this.currentSavings = currentSavings;
        if (customHousingRatioPercentage != null) this.customHousingRatioPercentage = customHousingRatioPercentage;
    }

    public BigDecimal getMonthlyIncome() {
        return monthlyIncome;
    }

    public void setMonthlyIncome(BigDecimal monthlyIncome) {
        this.monthlyIncome = monthlyIncome;
    }

    public BigDecimal getNonHousingLivingExpenses() {
        return nonHousingLivingExpenses != null ? nonHousingLivingExpenses : BigDecimal.ZERO;
    }

    public void setNonHousingLivingExpenses(BigDecimal nonHousingLivingExpenses) {
        this.nonHousingLivingExpenses = nonHousingLivingExpenses != null ? nonHousingLivingExpenses : BigDecimal.ZERO;
    }

    public BigDecimal getMonthlySavingsTarget() {
        return monthlySavingsTarget != null ? monthlySavingsTarget : BigDecimal.ZERO;
    }

    public void setMonthlySavingsTarget(BigDecimal monthlySavingsTarget) {
        this.monthlySavingsTarget = monthlySavingsTarget != null ? monthlySavingsTarget : BigDecimal.ZERO;
    }

    public BigDecimal getCurrentSavings() {
        return currentSavings;
    }

    public void setCurrentSavings(BigDecimal currentSavings) {
        this.currentSavings = currentSavings;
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
