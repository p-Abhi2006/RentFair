package com.rentfair.dto.finance;

import java.math.BigDecimal;

/**
 * Details of a specific housing budget tier (Conservative 25%, Standard 30%, Stretched 35%, Custom).
 */
public class BudgetTierBreakdownDto {
    private String tierName;
    private BigDecimal percentageOfIncome;
    private BigDecimal maxMonthlyRent;
    private BigDecimal remainingMonthlySavings;
    private String description;

    public BudgetTierBreakdownDto() {
    }

    public BudgetTierBreakdownDto(String tierName, BigDecimal percentageOfIncome,
                                 BigDecimal maxMonthlyRent, BigDecimal remainingMonthlySavings,
                                 String description) {
        this.tierName = tierName;
        this.percentageOfIncome = percentageOfIncome;
        this.maxMonthlyRent = maxMonthlyRent;
        this.remainingMonthlySavings = remainingMonthlySavings;
        this.description = description;
    }

    public String getTierName() {
        return tierName;
    }

    public void setTierName(String tierName) {
        this.tierName = tierName;
    }

    public BigDecimal getPercentageOfIncome() {
        return percentageOfIncome;
    }

    public void setPercentageOfIncome(BigDecimal percentageOfIncome) {
        this.percentageOfIncome = percentageOfIncome;
    }

    public BigDecimal getMaxMonthlyRent() {
        return maxMonthlyRent;
    }

    public void setMaxMonthlyRent(BigDecimal maxMonthlyRent) {
        this.maxMonthlyRent = maxMonthlyRent;
    }

    public BigDecimal getRemainingMonthlySavings() {
        return remainingMonthlySavings;
    }

    public void setRemainingMonthlySavings(BigDecimal remainingMonthlySavings) {
        this.remainingMonthlySavings = remainingMonthlySavings;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}

