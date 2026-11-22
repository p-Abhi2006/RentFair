package com.rentfair.dto.finance;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * Encapsulates the financial parameters of a specific rental property.
 */
public class PropertyFinancialProfileDto {

    private String propertyId;
    private String propertyTitle;
    private String locality;

    @NotNull(message = "Monthly rent is required.")
    @DecimalMin(value = "1.00", message = "Monthly rent must be strictly greater than zero.")
    private BigDecimal monthlyRent;

    @DecimalMin(value = "0.00", message = "Maintenance charges cannot be negative.")
    private BigDecimal maintenanceCharges = BigDecimal.ZERO;

    @DecimalMin(value = "0.00", message = "Utility expenses cannot be negative.")
    private BigDecimal utilityExpenses = BigDecimal.ZERO;

    @DecimalMin(value = "0.00", message = "Commute expenses cannot be negative.")
    private BigDecimal commuteExpenses = BigDecimal.ZERO;

    @DecimalMin(value = "0.00", message = "Other recurring expenses cannot be negative.")
    private BigDecimal otherHousingExpenses = BigDecimal.ZERO;

    @DecimalMin(value = "0.00", message = "Security deposit cannot be negative.")
    private BigDecimal securityDeposit;

    @DecimalMin(value = "0.00", message = "Brokerage fee cannot be negative.")
    private BigDecimal brokerageFee = BigDecimal.ZERO;

    @DecimalMin(value = "0.00", message = "Moving expenses cannot be negative.")
    private BigDecimal movingAndSetupCosts = BigDecimal.ZERO;

    public PropertyFinancialProfileDto() {
    }

    public PropertyFinancialProfileDto(String propertyId, String propertyTitle, String locality,
                                      BigDecimal monthlyRent, BigDecimal maintenanceCharges,
                                      BigDecimal utilityExpenses, BigDecimal commuteExpenses,
                                      BigDecimal otherHousingExpenses, BigDecimal securityDeposit,
                                      BigDecimal brokerageFee, BigDecimal movingAndSetupCosts) {
        this.propertyId = propertyId;
        this.propertyTitle = propertyTitle;
        this.locality = locality;
        this.monthlyRent = monthlyRent;
        if (maintenanceCharges != null) this.maintenanceCharges = maintenanceCharges;
        if (utilityExpenses != null) this.utilityExpenses = utilityExpenses;
        if (commuteExpenses != null) this.commuteExpenses = commuteExpenses;
        if (otherHousingExpenses != null) this.otherHousingExpenses = otherHousingExpenses;
        this.securityDeposit = securityDeposit;
        if (brokerageFee != null) this.brokerageFee = brokerageFee;
        if (movingAndSetupCosts != null) this.movingAndSetupCosts = movingAndSetupCosts;
    }

    public String getPropertyId() {
        return propertyId;
    }

    public void setPropertyId(String propertyId) {
        this.propertyId = propertyId;
    }

    public String getPropertyTitle() {
        return propertyTitle;
    }

    public void setPropertyTitle(String propertyTitle) {
        this.propertyTitle = propertyTitle;
    }

    public String getLocality() {
        return locality;
    }

    public void setLocality(String locality) {
        this.locality = locality;
    }

    public BigDecimal getMonthlyRent() {
        return monthlyRent;
    }

    public void setMonthlyRent(BigDecimal monthlyRent) {
        this.monthlyRent = monthlyRent;
    }

    public BigDecimal getMaintenanceCharges() {
        return maintenanceCharges != null ? maintenanceCharges : BigDecimal.ZERO;
    }

    public void setMaintenanceCharges(BigDecimal maintenanceCharges) {
        this.maintenanceCharges = maintenanceCharges != null ? maintenanceCharges : BigDecimal.ZERO;
    }

    public BigDecimal getUtilityExpenses() {
        return utilityExpenses != null ? utilityExpenses : BigDecimal.ZERO;
    }

    public void setUtilityExpenses(BigDecimal utilityExpenses) {
        this.utilityExpenses = utilityExpenses != null ? utilityExpenses : BigDecimal.ZERO;
    }

    public BigDecimal getCommuteExpenses() {
        return commuteExpenses != null ? commuteExpenses : BigDecimal.ZERO;
    }

    public void setCommuteExpenses(BigDecimal commuteExpenses) {
        this.commuteExpenses = commuteExpenses != null ? commuteExpenses : BigDecimal.ZERO;
    }

    public BigDecimal getOtherHousingExpenses() {
        return otherHousingExpenses != null ? otherHousingExpenses : BigDecimal.ZERO;
    }

    public void setOtherHousingExpenses(BigDecimal otherHousingExpenses) {
        this.otherHousingExpenses = otherHousingExpenses != null ? otherHousingExpenses : BigDecimal.ZERO;
    }

    public BigDecimal getSecurityDeposit() {
        return securityDeposit;
    }

    public void setSecurityDeposit(BigDecimal securityDeposit) {
        this.securityDeposit = securityDeposit;
    }

    public BigDecimal getBrokerageFee() {
        return brokerageFee != null ? brokerageFee : BigDecimal.ZERO;
    }

    public void setBrokerageFee(BigDecimal brokerageFee) {
        this.brokerageFee = brokerageFee != null ? brokerageFee : BigDecimal.ZERO;
    }

    public BigDecimal getMovingAndSetupCosts() {
        return movingAndSetupCosts != null ? movingAndSetupCosts : BigDecimal.ZERO;
    }

    public void setMovingAndSetupCosts(BigDecimal movingAndSetupCosts) {
        this.movingAndSetupCosts = movingAndSetupCosts != null ? movingAndSetupCosts : BigDecimal.ZERO;
    }
}
