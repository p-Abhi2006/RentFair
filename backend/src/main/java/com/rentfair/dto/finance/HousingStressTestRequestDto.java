package com.rentfair.dto.finance;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * Request payload to initiate deterministic housing financial stress tests.
 */
public class HousingStressTestRequestDto {

    @NotNull(message = "Property financial profile is required.")
    @Valid
    private PropertyFinancialProfileDto property;

    @NotNull(message = "User financial context is required.")
    @Valid
    private UserFinancialContextDto userProfile;

    @DecimalMin(value = "0.00", message = "Income reduction percentage cannot be negative.")
    @DecimalMax(value = "90.00", message = "Income reduction percentage cannot exceed 90%.")
    private BigDecimal customIncomeReductionPercentage = new BigDecimal("15.00");

    @DecimalMin(value = "0.00", message = "Rent escalation percentage cannot be negative.")
    @DecimalMax(value = "100.00", message = "Rent escalation percentage cannot exceed 100%.")
    private BigDecimal customRentEscalationPercentage = new BigDecimal("10.00");

    @DecimalMin(value = "0.00", message = "Utility/commute inflation percentage cannot be negative.")
    @DecimalMax(value = "100.00", message = "Utility/commute inflation percentage cannot exceed 100%.")
    private BigDecimal customUtilityCommuteInflationPercentage = new BigDecimal("20.00");

    public HousingStressTestRequestDto() {
    }

    public HousingStressTestRequestDto(PropertyFinancialProfileDto property, UserFinancialContextDto userProfile) {
        this.property = property;
        this.userProfile = userProfile;
    }

    public HousingStressTestRequestDto(PropertyFinancialProfileDto property, UserFinancialContextDto userProfile,
                                      BigDecimal customIncomeReductionPercentage,
                                      BigDecimal customRentEscalationPercentage,
                                      BigDecimal customUtilityCommuteInflationPercentage) {
        this.property = property;
        this.userProfile = userProfile;
        if (customIncomeReductionPercentage != null) this.customIncomeReductionPercentage = customIncomeReductionPercentage;
        if (customRentEscalationPercentage != null) this.customRentEscalationPercentage = customRentEscalationPercentage;
        if (customUtilityCommuteInflationPercentage != null) this.customUtilityCommuteInflationPercentage = customUtilityCommuteInflationPercentage;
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

    public BigDecimal getCustomIncomeReductionPercentage() {
        return customIncomeReductionPercentage != null ? customIncomeReductionPercentage : new BigDecimal("15.00");
    }

    public void setCustomIncomeReductionPercentage(BigDecimal customIncomeReductionPercentage) {
        this.customIncomeReductionPercentage = customIncomeReductionPercentage != null
                ? customIncomeReductionPercentage
                : new BigDecimal("15.00");
    }

    public BigDecimal getCustomRentEscalationPercentage() {
        return customRentEscalationPercentage != null ? customRentEscalationPercentage : new BigDecimal("10.00");
    }

    public void setCustomRentEscalationPercentage(BigDecimal customRentEscalationPercentage) {
        this.customRentEscalationPercentage = customRentEscalationPercentage != null
                ? customRentEscalationPercentage
                : new BigDecimal("10.00");
    }

    public BigDecimal getCustomUtilityCommuteInflationPercentage() {
        return customUtilityCommuteInflationPercentage != null ? customUtilityCommuteInflationPercentage : new BigDecimal("20.00");
    }

    public void setCustomUtilityCommuteInflationPercentage(BigDecimal customUtilityCommuteInflationPercentage) {
        this.customUtilityCommuteInflationPercentage = customUtilityCommuteInflationPercentage != null
                ? customUtilityCommuteInflationPercentage
                : new BigDecimal("20.00");
    }
}
