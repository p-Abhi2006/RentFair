package com.rentfair.dto.finance;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public class SingleAffordabilityRequestDto {

    @Valid
    @NotNull(message = "Property details are required.")
    private PropertyFinancialProfileDto property;

    @Valid
    @NotNull(message = "User financial context is required.")
    private UserFinancialContextDto userProfile;

    public SingleAffordabilityRequestDto() {
    }

    public SingleAffordabilityRequestDto(PropertyFinancialProfileDto property, UserFinancialContextDto userProfile) {
        this.property = property;
        this.userProfile = userProfile;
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
}
