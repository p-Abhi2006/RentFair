package com.rentfair.dto.finance;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Structured financial advisor explanation and diagnosis.
 * Clearly differentiates deterministic calculations from AI interpretations
 * and includes verifiable calculation references and provenance metadata.
 */
public class AiDiagnosisResponseDto {

    private String executiveVerdict; // RECOMMENDED, PROCEED_WITH_CAUTION, HIGH_RISK, CRITICAL_DEFICIT
    private String diagnosisSummary;
    private String cashFlowAnalysis;
    private String moveInDrainAnalysis;
    private String stressTestResilienceAnalysis;

    private List<String> keyRiskFactors = new ArrayList<>();
    private List<String> tacticalNegotiationPoints = new ArrayList<>();
    private List<String> actionPlan = new ArrayList<>();

    // Grounding verification references
    private AdvisorCalculationReferencesDto calculationReferences;

    // Provenance & Metadata
    private String provenance; // GEMINI_AI, RULE_BASED_FALLBACK
    private String modelName;
    private String disclaimer = "RentFair Intelligence provides analytical financial simulations for informational purposes. Verify all lease terms independently.";
    private String generatedAt = Instant.now().toString();

    public AiDiagnosisResponseDto() {
    }

    public String getExecutiveVerdict() {
        return executiveVerdict;
    }

    public void setExecutiveVerdict(String executiveVerdict) {
        this.executiveVerdict = executiveVerdict;
    }

    public String getDiagnosisSummary() {
        return diagnosisSummary;
    }

    public void setDiagnosisSummary(String diagnosisSummary) {
        this.diagnosisSummary = diagnosisSummary;
    }

    public String getCashFlowAnalysis() {
        return cashFlowAnalysis;
    }

    public void setCashFlowAnalysis(String cashFlowAnalysis) {
        this.cashFlowAnalysis = cashFlowAnalysis;
    }

    public String getMoveInDrainAnalysis() {
        return moveInDrainAnalysis;
    }

    public void setMoveInDrainAnalysis(String moveInDrainAnalysis) {
        this.moveInDrainAnalysis = moveInDrainAnalysis;
    }

    public String getStressTestResilienceAnalysis() {
        return stressTestResilienceAnalysis;
    }

    public void setStressTestResilienceAnalysis(String stressTestResilienceAnalysis) {
        this.stressTestResilienceAnalysis = stressTestResilienceAnalysis;
    }

    public List<String> getKeyRiskFactors() {
        return keyRiskFactors;
    }

    public void setKeyRiskFactors(List<String> keyRiskFactors) {
        this.keyRiskFactors = keyRiskFactors != null ? keyRiskFactors : new ArrayList<>();
    }

    public List<String> getTacticalNegotiationPoints() {
        return tacticalNegotiationPoints;
    }

    public void setTacticalNegotiationPoints(List<String> tacticalNegotiationPoints) {
        this.tacticalNegotiationPoints = tacticalNegotiationPoints != null ? tacticalNegotiationPoints : new ArrayList<>();
    }

    public List<String> getActionPlan() {
        return actionPlan;
    }

    public void setActionPlan(List<String> actionPlan) {
        this.actionPlan = actionPlan != null ? actionPlan : new ArrayList<>();
    }

    public AdvisorCalculationReferencesDto getCalculationReferences() {
        return calculationReferences;
    }

    public void setCalculationReferences(AdvisorCalculationReferencesDto calculationReferences) {
        this.calculationReferences = calculationReferences;
    }

    public String getProvenance() {
        return provenance;
    }

    public void setProvenance(String provenance) {
        this.provenance = provenance;
    }

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public String getDisclaimer() {
        return disclaimer;
    }

    public void setDisclaimer(String disclaimer) {
        this.disclaimer = disclaimer;
    }

    public String getGeneratedAt() {
        return generatedAt;
    }

    public void setGeneratedAt(String generatedAt) {
        this.generatedAt = generatedAt;
    }
}
