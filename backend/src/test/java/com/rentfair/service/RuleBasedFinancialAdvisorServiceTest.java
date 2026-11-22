package com.rentfair.service;

import com.rentfair.dto.finance.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class RuleBasedFinancialAdvisorServiceTest {

    private RuleBasedFinancialAdvisorService advisorService;
    private AffordabilityCalculationService affordabilityService;
    private HousingStressTestService stressTestService;

    @BeforeEach
    void setUp() {
        advisorService = new RuleBasedFinancialAdvisorService();
        affordabilityService = new AffordabilityCalculationService();
        stressTestService = new HousingStressTestService();
    }

    private PropertyFinancialProfileDto createProperty() {
        return new PropertyFinancialProfileDto(
                "prop-1",
                "2 BHK Whitefield Apartment",
                "Whitefield",
                new BigDecimal("28000.00"),
                new BigDecimal("3500.00"),
                new BigDecimal("2500.00"),
                new BigDecimal("1500.00"),
                BigDecimal.ZERO,
                new BigDecimal("84000.00"),
                BigDecimal.ZERO,
                new BigDecimal("5000.00")
        );
    }

    private UserFinancialContextDto createUser() {
        return new UserFinancialContextDto(
                new BigDecimal("95000.00"),
                new BigDecimal("35000.00"),
                new BigDecimal("20000.00"),
                new BigDecimal("200000.00"),
                new BigDecimal("30.00")
        );
    }

    @Test
    @DisplayName("Generates comprehensive deterministic diagnosis with RULE_BASED_FALLBACK provenance")
    void testDiagnosisGeneration() {
        PropertyFinancialProfileDto property = createProperty();
        UserFinancialContextDto user = createUser();

        SingleAffordabilityResponseDto affordability = affordabilityService.evaluateProperty(property, user);
        HousingStressTestResponseDto stressTest = stressTestService.executeStressTest(new HousingStressTestRequestDto(property, user));

        AdvisorCalculationReferencesDto references = new AdvisorCalculationReferencesDto();
        references.setMonthlyIncome(user.getMonthlyIncome());
        references.setMonthlyRent(property.getMonthlyRent());
        references.setTotalHousingOutflow(affordability.getTotalMonthlyHousingOutflow());

        AiDiagnosisResponseDto diagnosis = advisorService.generateDiagnosis(property, user, affordability, stressTest, references);

        assertNotNull(diagnosis);
        assertEquals("RULE_BASED_FALLBACK", diagnosis.getProvenance());
        assertEquals("RentFair Deterministic Rules Engine v2.0", diagnosis.getModelName());
        assertNotNull(diagnosis.getExecutiveVerdict());
        assertNotNull(diagnosis.getDiagnosisSummary());
        assertNotNull(diagnosis.getCashFlowAnalysis());
        assertNotNull(diagnosis.getMoveInDrainAnalysis());
        assertNotNull(diagnosis.getStressTestResilienceAnalysis());
        assertFalse(diagnosis.getKeyRiskFactors().isEmpty());
        assertFalse(diagnosis.getTacticalNegotiationPoints().isEmpty());
        assertFalse(diagnosis.getActionPlan().isEmpty());
        assertSame(references, diagnosis.getCalculationReferences());
    }

    @Test
    @DisplayName("Answers lease negotiation question with specific tactical leverage")
    void testNegotiationQuestionAnswer() {
        PropertyFinancialProfileDto property = createProperty();
        UserFinancialContextDto user = createUser();

        SingleAffordabilityResponseDto affordability = affordabilityService.evaluateProperty(property, user);
        HousingStressTestResponseDto stressTest = stressTestService.executeStressTest(new HousingStressTestRequestDto(property, user));
        AdvisorCalculationReferencesDto references = new AdvisorCalculationReferencesDto();

        AiQnaResponseDto qna = advisorService.answerQuestion(
                "How should I negotiate the deposit and rent for this flat?",
                property, user, affordability, stressTest, references
        );

        assertNotNull(qna);
        assertEquals("RULE_BASED_FALLBACK", qna.getProvenance());
        assertTrue(qna.getAnswer().contains("negotiate"));
        assertTrue(qna.getAnswer().contains("deposit"));
        assertFalse(qna.getKeyObservations().isEmpty());
        assertFalse(qna.getRelevantCalculations().isEmpty());
    }

    @Test
    @DisplayName("Answers income shock and variable pay loss question citing exact stressed figures")
    void testIncomeDropQuestionAnswer() {
        PropertyFinancialProfileDto property = createProperty();
        UserFinancialContextDto user = createUser();

        SingleAffordabilityResponseDto affordability = affordabilityService.evaluateProperty(property, user);
        HousingStressTestResponseDto stressTest = stressTestService.executeStressTest(new HousingStressTestRequestDto(property, user));
        AdvisorCalculationReferencesDto references = new AdvisorCalculationReferencesDto();

        AiQnaResponseDto qna = advisorService.answerQuestion(
                "What happens if my variable pay or bonus drops by 15%?",
                property, user, affordability, stressTest, references
        );

        assertNotNull(qna);
        assertEquals("RULE_BASED_FALLBACK", qna.getProvenance());
        assertTrue(qna.getAnswer().contains("15% reduction"));
        assertTrue(qna.getAnswer().contains(stressTest.getIncomeShockScenario().getStressedMonthlyIncome().toPlainString()));
    }
}
