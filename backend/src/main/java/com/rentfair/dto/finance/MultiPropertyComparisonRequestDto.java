package com.rentfair.dto.finance;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Request payload to compare up to 4 rental properties against a single user financial profile.
 */
public class MultiPropertyComparisonRequestDto {

    @Valid
    @NotEmpty(message = "At least one property must be provided for comparison.")
    @Size(min = 1, max = 4, message = "Comparison supports between 1 and 4 rental properties.")
    private List<PropertyFinancialProfileDto> properties;

    @Valid
    @NotNull(message = "User financial context is required.")
    private UserFinancialContextDto userProfile;

    public MultiPropertyComparisonRequestDto() {
    }

    public MultiPropertyComparisonRequestDto(List<PropertyFinancialProfileDto> properties, UserFinancialContextDto userProfile) {
        this.properties = properties;
        this.userProfile = userProfile;
    }

    public List<PropertyFinancialProfileDto> getProperties() {
        return properties;
    }

    public void setProperties(List<PropertyFinancialProfileDto> properties) {
        this.properties = properties;
    }

    public UserFinancialContextDto getUserProfile() {
        return userProfile;
    }

    public void setUserProfile(UserFinancialContextDto userProfile) {
        this.userProfile = userProfile;
    }
}
