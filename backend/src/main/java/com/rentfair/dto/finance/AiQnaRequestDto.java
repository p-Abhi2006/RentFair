package com.rentfair.dto.finance;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Natural-language question payload submitted by the user about their housing finances.
 */
public class AiQnaRequestDto {

    @NotNull(message = "Property financial profile is required.")
    @Valid
    private PropertyFinancialProfileDto property;

    @NotNull(message = "User financial context is required.")
    @Valid
    private UserFinancialContextDto userProfile;

    @NotBlank(message = "Question text cannot be blank.")
    @Size(max = 500, message = "Question text cannot exceed 500 characters.")
    private String question;

    public AiQnaRequestDto() {
    }

    public AiQnaRequestDto(PropertyFinancialProfileDto property, UserFinancialContextDto userProfile, String question) {
        this.property = property;
        this.userProfile = userProfile;
        this.question = question;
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

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }
}
