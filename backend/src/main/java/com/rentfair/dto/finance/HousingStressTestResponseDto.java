package com.rentfair.dto.finance;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Complete response containing baseline metrics, scenario outcomes, compound crisis,
 * risk factors, and actionable mitigations.
 */
public class HousingStressTestResponseDto {

    private PropertyFinancialProfileDto property;
    private UserFinancialContextDto userProfile;

    // Baseline & Scenarios
    private StressScenarioResultDto baselinePosition;
    private StressScenarioResultDto incomeShockScenario;
    private StressScenarioResultDto rentEscalationScenario;
    private StressScenarioResultDto expenseInflationScenario;
    private StressScenarioResultDto compoundCrisisScenario;

    private Map<String, StressScenarioResultDto> allScenarios = new LinkedHashMap<>();

    // Qualitative Synthesis
    private String overallResilienceGrade; // HIGHLY_RESILIENT, MODERATELY_VULNERABLE, HIGH_RISK, CRITICAL_DEFICIT
    private String resilienceSummary;
    private List<String> primaryRiskFactors = new ArrayList<>();
    private List<String> actionableRecommendations = new ArrayList<>();
    private String calculatedAt = Instant.now().toString();

    public HousingStressTestResponseDto() {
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

    public StressScenarioResultDto getBaselinePosition() {
        return baselinePosition;
    }

    public void setBaselinePosition(StressScenarioResultDto baselinePosition) {
        this.baselinePosition = baselinePosition;
    }

    public StressScenarioResultDto getIncomeShockScenario() {
        return incomeShockScenario;
    }

    public void setIncomeShockScenario(StressScenarioResultDto incomeShockScenario) {
        this.incomeShockScenario = incomeShockScenario;
    }

    public StressScenarioResultDto getRentEscalationScenario() {
        return rentEscalationScenario;
    }

    public void setRentEscalationScenario(StressScenarioResultDto rentEscalationScenario) {
        this.rentEscalationScenario = rentEscalationScenario;
    }

    public StressScenarioResultDto getExpenseInflationScenario() {
        return expenseInflationScenario;
    }

    public void setExpenseInflationScenario(StressScenarioResultDto expenseInflationScenario) {
        this.expenseInflationScenario = expenseInflationScenario;
    }

    public StressScenarioResultDto getCompoundCrisisScenario() {
        return compoundCrisisScenario;
    }

    public void setCompoundCrisisScenario(StressScenarioResultDto compoundCrisisScenario) {
        this.compoundCrisisScenario = compoundCrisisScenario;
    }

    public Map<String, StressScenarioResultDto> getAllScenarios() {
        return allScenarios;
    }

    public void setAllScenarios(Map<String, StressScenarioResultDto> allScenarios) {
        this.allScenarios = allScenarios != null ? allScenarios : new LinkedHashMap<>();
    }

    public String getOverallResilienceGrade() {
        return overallResilienceGrade;
    }

    public void setOverallResilienceGrade(String overallResilienceGrade) {
        this.overallResilienceGrade = overallResilienceGrade;
    }

    public String getResilienceSummary() {
        return resilienceSummary;
    }

    public void setResilienceSummary(String resilienceSummary) {
        this.resilienceSummary = resilienceSummary;
    }

    public List<String> getPrimaryRiskFactors() {
        return primaryRiskFactors;
    }

    public void setPrimaryRiskFactors(List<String> primaryRiskFactors) {
        this.primaryRiskFactors = primaryRiskFactors != null ? primaryRiskFactors : new ArrayList<>();
    }

    public List<String> getActionableRecommendations() {
        return actionableRecommendations;
    }

    public void setActionableRecommendations(List<String> actionableRecommendations) {
        this.actionableRecommendations = actionableRecommendations != null ? actionableRecommendations : new ArrayList<>();
    }

    public String getCalculatedAt() {
        return calculatedAt;
    }

    public void setCalculatedAt(String calculatedAt) {
        this.calculatedAt = calculatedAt;
    }
}
