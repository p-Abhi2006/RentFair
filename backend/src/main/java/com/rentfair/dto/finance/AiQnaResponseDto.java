package com.rentfair.dto.finance;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Natural-language answer strictly grounded in the tenant's verified financial calculations.
 */
public class AiQnaResponseDto {

    private String question;
    private String answer;
    private List<String> keyObservations = new ArrayList<>();
    private List<String> relevantCalculations = new ArrayList<>();

    private AdvisorCalculationReferencesDto calculationReferences;

    // Provenance & Metadata
    private String provenance; // GEMINI_AI, RULE_BASED_FALLBACK
    private String modelName;
    private String generatedAt = Instant.now().toString();

    public AiQnaResponseDto() {
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public List<String> getKeyObservations() {
        return keyObservations;
    }

    public void setKeyObservations(List<String> keyObservations) {
        this.keyObservations = keyObservations != null ? keyObservations : new ArrayList<>();
    }

    public List<String> getRelevantCalculations() {
        return relevantCalculations;
    }

    public void setRelevantCalculations(List<String> relevantCalculations) {
        this.relevantCalculations = relevantCalculations != null ? relevantCalculations : new ArrayList<>();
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

    public String getGeneratedAt() {
        return generatedAt;
    }

    public void setGeneratedAt(String generatedAt) {
        this.generatedAt = generatedAt;
    }
}
