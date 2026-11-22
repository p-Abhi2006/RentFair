package com.rentfair.dto.finance;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request payload to generate a comprehensive AI-grounded financial diagnosis.
 */
public class AiDiagnosisRequestDto {

    @NotNull(message = "Property financial profile is required.")
    @Valid
    private PropertyFinancialProfileDto property;

    @NotNull(message = "User financial context is required.")
    @Valid
    private UserFinancialContextDto userProfile;

    @Size(max = 300, message = "Specific focus area text cannot exceed 300 characters.")
    private String specificFocusArea;

    public AiDiagnosisRequestDto() {
    }

    public AiDiagnosisRequestDto(PropertyFinancialProfileDto property, UserFinancialContextDto userProfile) {
        this.property = property;
        this.userProfile = userProfile;
    }

    public AiDiagnosisRequestDto(PropertyFinancialProfileDto property, UserFinancialContextDto userProfile, String specificFocusArea) {
        this.property = property;
        this.userProfile = userProfile;
        this.specificFocusArea = specificFocusArea;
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

    public String getSpecificFocusArea() {
        return specificFocusArea;
    }

    public void setSpecificFocusArea(String specificFocusArea) {
        this.specificFocusArea = specificFocusArea;
    }
}
