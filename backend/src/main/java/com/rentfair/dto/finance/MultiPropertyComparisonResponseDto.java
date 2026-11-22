package com.rentfair.dto.finance;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Comparative financial evaluation across up to 4 rental properties.
 */
public class MultiPropertyComparisonResponseDto {

    private List<SingleAffordabilityResponseDto> evaluatedProperties = new ArrayList<>();
    private String bestChoicePropertyId;
    private String bestChoicePropertyTitle;
    private String bestChoiceRationale;

    // Fast comparison rankings (Property title / ID -> Amount)
    private Map<String, BigDecimal> monthlyOutflowRankings = new LinkedHashMap<>();
    private Map<String, BigDecimal> moveInCostRankings = new LinkedHashMap<>();
    private Map<String, BigDecimal> annualCostRankings = new LinkedHashMap<>();

    private List<String> comparativeInsights = new ArrayList<>();

    public MultiPropertyComparisonResponseDto() {
    }

    public List<SingleAffordabilityResponseDto> getEvaluatedProperties() {
        return evaluatedProperties;
    }

    public void setEvaluatedProperties(List<SingleAffordabilityResponseDto> evaluatedProperties) {
        this.evaluatedProperties = evaluatedProperties;
    }

    public String getBestChoicePropertyId() {
        return bestChoicePropertyId;
    }

    public void setBestChoicePropertyId(String bestChoicePropertyId) {
        this.bestChoicePropertyId = bestChoicePropertyId;
    }

    public String getBestChoicePropertyTitle() {
        return bestChoicePropertyTitle;
    }

    public void setBestChoicePropertyTitle(String bestChoicePropertyTitle) {
        this.bestChoicePropertyTitle = bestChoicePropertyTitle;
    }

    public String getBestChoiceRationale() {
        return bestChoiceRationale;
    }

    public void setBestChoiceRationale(String bestChoiceRationale) {
        this.bestChoiceRationale = bestChoiceRationale;
    }

    public Map<String, BigDecimal> getMonthlyOutflowRankings() {
        return monthlyOutflowRankings;
    }

    public void setMonthlyOutflowRankings(Map<String, BigDecimal> monthlyOutflowRankings) {
        this.monthlyOutflowRankings = monthlyOutflowRankings;
    }

    public Map<String, BigDecimal> getMoveInCostRankings() {
        return moveInCostRankings;
    }

    public void setMoveInCostRankings(Map<String, BigDecimal> moveInCostRankings) {
        this.moveInCostRankings = moveInCostRankings;
    }

    public Map<String, BigDecimal> getAnnualCostRankings() {
        return annualCostRankings;
    }

    public void setAnnualCostRankings(Map<String, BigDecimal> annualCostRankings) {
        this.annualCostRankings = annualCostRankings;
    }

    public List<String> getComparativeInsights() {
        return comparativeInsights;
    }

    public void setComparativeInsights(List<String> comparativeInsights) {
        this.comparativeInsights = comparativeInsights;
    }
}
