package com.rentfair.service;

import com.rentfair.dto.finance.*;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Deterministic financial advisory engine.
 * Generates comprehensive, mathematically sound financial diagnoses and answers
 * when an LLM provider is unconfigured, throttled, or unreachable.
 */
@Service
public class RuleBasedFinancialAdvisorService {

    public static final String PROVENANCE_FALLBACK = "RULE_BASED_FALLBACK";
    public static final String ENGINE_MODEL_NAME = "RentFair Deterministic Rules Engine v2.0";

    public AiDiagnosisResponseDto generateDiagnosis(
            PropertyFinancialProfileDto property,
            UserFinancialContextDto userProfile,
            SingleAffordabilityResponseDto affordability,
            HousingStressTestResponseDto stressTest,
            AdvisorCalculationReferencesDto references
    ) {
        AiDiagnosisResponseDto response = new AiDiagnosisResponseDto();
        response.setCalculationReferences(references);
        response.setProvenance(PROVENANCE_FALLBACK);
        response.setModelName(ENGINE_MODEL_NAME);

        // 1. Executive Verdict
        String verdict = determineVerdict(affordability, stressTest);
        response.setExecutiveVerdict(verdict);

        // 2. Diagnosis Summary
        response.setDiagnosisSummary(buildDiagnosisSummary(property, userProfile, affordability, stressTest, verdict));

        // 3. Cash Flow Analysis
        response.setCashFlowAnalysis(buildCashFlowAnalysis(userProfile, affordability));

        // 4. Move-In Capital Drain Analysis
        response.setMoveInDrainAnalysis(buildMoveInAnalysis(property, userProfile, affordability));

        // 5. Stress Test Resilience Analysis
        response.setStressTestResilienceAnalysis(buildStressTestAnalysis(stressTest));

        // 6. Key Risk Factors
        response.setKeyRiskFactors(extractRiskFactors(affordability, stressTest));

        // 7. Tactical Negotiation Points
        response.setTacticalNegotiationPoints(buildNegotiationPoints(property, affordability, stressTest));

        // 8. Action Plan
        response.setActionPlan(buildActionPlan(verdict, affordability, stressTest));

        return response;
    }

    public AiQnaResponseDto answerQuestion(
            String rawQuestion,
            PropertyFinancialProfileDto property,
            UserFinancialContextDto userProfile,
            SingleAffordabilityResponseDto affordability,
            HousingStressTestResponseDto stressTest,
            AdvisorCalculationReferencesDto references
    ) {
        AiQnaResponseDto response = new AiQnaResponseDto();
        response.setQuestion(rawQuestion);
        response.setCalculationReferences(references);
        response.setProvenance(PROVENANCE_FALLBACK);
        response.setModelName(ENGINE_MODEL_NAME);

        String q = rawQuestion != null ? rawQuestion.toLowerCase(Locale.ROOT) : "";

        String answer;
        List<String> keyObservations = new ArrayList<>();
        List<String> relevantCalculations = new ArrayList<>();

        if (q.contains("negotiat") || q.contains("discount") || q.contains("bargain") || q.contains("lower")) {
            answer = "To negotiate effectively for this property, leverage your financial profile and local benchmarks: "
                    + "1) Propose a 2-year lease lock-in in exchange for a ₹"
                    + property.getMonthlyRent().multiply(new BigDecimal("0.05")).toPlainString()
                    + " (5%) discount on monthly rent. "
                    + "2) If deposit is ₹" + affordability.getSecurityDeposit().toPlainString() + ", negotiate down to 2–3 months rent, saving up to ₹"
                    + affordability.getSecurityDeposit().subtract(property.getMonthlyRent().multiply(new BigDecimal("2.0"))).max(BigDecimal.ZERO).toPlainString()
                    + " in upfront liquidity. "
                    + "3) Request that recurring maintenance of ₹" + property.getMaintenanceCharges().toPlainString() + " be included in base rent.";
            keyObservations.add("Tenants with verified steady income can trade tenure stability for rent reductions.");
            relevantCalculations.add("Current Rent: ₹" + property.getMonthlyRent().toPlainString() + "/month");
            relevantCalculations.add("Upfront Deposit: ₹" + affordability.getSecurityDeposit().toPlainString());

        } else if (q.contains("bonus") || q.contains("income drop") || q.contains("pay cut") || q.contains("job loss")) {
            StressScenarioResultDto incomeShock = stressTest.getIncomeShockScenario();
            answer = "Under a 15% reduction in your net monthly income (reducing earnings from ₹"
                    + userProfile.getMonthlyIncome().toPlainString() + " to ₹"
                    + incomeShock.getStressedMonthlyIncome().toPlainString() + "), your remaining disposable income becomes ₹"
                    + incomeShock.getStressedDisposableIncome().toPlainString() + "/month. "
                    + (incomeShock.getStressedDisposableIncome().compareTo(BigDecimal.ZERO) < 0
                    ? "WARNING: This results in immediate negative cash flow of ₹"
                    + incomeShock.getStressedDisposableIncome().abs().toPlainString() + "/month."
                    : "You remain cash-flow positive, but your monthly savings cushion drops by ₹"
                    + incomeShock.getSavingsCapacityDelta().abs().toPlainString() + ".");
            keyObservations.add("Under income disruption, housing absorbs " + incomeShock.getHousingCostToIncomeRatio().toPlainString() + "% of earnings.");
            relevantCalculations.add("Stressed Disposable Income: ₹" + incomeShock.getStressedDisposableIncome().toPlainString());
            relevantCalculations.add("Stressed Housing Ratio: " + incomeShock.getHousingCostToIncomeRatio().toPlainString() + "%");

        } else if (q.contains("deposit") || q.contains("move-in") || q.contains("upfront") || q.contains("brokerage")) {
            StringBuilder ans = new StringBuilder();
            ans.append("Your total move-in cost is ₹").append(affordability.getTotalMoveInCost().toPlainString()).append(" (Deposit: ₹")
                    .append(affordability.getSecurityDeposit().toPlainString()).append(", First Month Rent: ₹")
                    .append(affordability.getFirstMonthRent().toPlainString()).append(", Brokerage: ₹")
                    .append(affordability.getBrokerageFee().toPlainString()).append(", Moving: ₹")
                    .append(affordability.getMovingAndSetupCosts().toPlainString()).append("). ");
            if (affordability.getMoveInDrainPercentage() != null && affordability.getRemainingSavingsAfterMoveIn() != null) {
                ans.append("This will consume ").append(affordability.getMoveInDrainPercentage().toPlainString()).append("% of your liquid savings. ");
                if (affordability.getRemainingSavingsAfterMoveIn().compareTo(BigDecimal.ZERO) > 0) {
                    ans.append("Leaving ₹").append(affordability.getRemainingSavingsAfterMoveIn().toPlainString()).append(" in post-move-in liquid reserves (")
                            .append(affordability.getPostMoveInEmergencyRunwayMonths() != null ? affordability.getPostMoveInEmergencyRunwayMonths().toPlainString() : "0.0")
                            .append(" months of living runway).");
                } else {
                    ans.append("CRITICAL: Move-in costs exceed your available liquid savings by ₹")
                            .append(affordability.getRemainingSavingsAfterMoveIn().abs().toPlainString()).append(".");
                }
            } else {
                ans.append("Liquid savings was not specified, so percentage depletion and post-move-in runway cannot be determined.");
            }
            answer = ans.toString();
            keyObservations.add("Always maintain at least 3 months of living expenses untouched after paying move-in capital.");
            relevantCalculations.add("Total Move-in Cost: ₹" + affordability.getTotalMoveInCost().toPlainString());
            relevantCalculations.add("Post-Move-in Runway: " + (affordability.getPostMoveInEmergencyRunwayMonths() != null ? affordability.getPostMoveInEmergencyRunwayMonths().toPlainString() + " months" : "Unavailable"));

        } else if (q.contains("emergency") || q.contains("runway") || q.contains("savings")) {
            StressScenarioResultDto comp = stressTest.getCompoundCrisisScenario();
            String runwayStr = affordability.getPostMoveInEmergencyRunwayMonths() != null
                    ? affordability.getPostMoveInEmergencyRunwayMonths().toPlainString() + " months"
                    : "an unspecified amount (savings not provided)";
            answer = "Your post-move-in emergency runway is " + runwayStr
                    + " under normal conditions, and shrinks to "
                    + (comp.getEmergencyFundRunwayMonths() != null ? comp.getEmergencyFundRunwayMonths().toPlainString() + " months" : "an unavailable level")
                    + " in a compound financial crisis. "
                    + "Financial planning standards recommend holding at least 4 to 6 months of non-housing + housing expenses (₹"
                    + affordability.getTotalMonthlyExpenses().multiply(new BigDecimal("4.0")).toPlainString() + "–₹"
                    + affordability.getTotalMonthlyExpenses().multiply(new BigDecimal("6.0")).toPlainString() + ") in liquid reserves.";
            keyObservations.add("Emergency reserves should be parked in high-liquidity instruments, not locked in long-term assets.");
            relevantCalculations.add("Current Total Monthly Outflow: ₹" + affordability.getTotalMonthlyExpenses().toPlainString());
            relevantCalculations.add("Recommended Minimum Runway: 4.0 months");

        } else {
            String upfrontDrainStr = affordability.getMoveInDrainPercentage() != null
                    ? affordability.getMoveInDrainPercentage().toPlainString() + "% of liquid savings"
                    : "liquid savings not specified";
            answer = "Based on your verified financial profile, this property requires a total monthly outlay of ₹"
                    + affordability.getTotalMonthlyHousingOutflow().toPlainString() + " ("
                    + affordability.getHousingCostRatio().toPlainString() + "% of income) and upfront capital of ₹"
                    + affordability.getTotalMoveInCost().toPlainString() + " ("
                    + upfrontDrainStr + "). "
                    + "After all monthly commitments and housing costs, your remaining disposable cash is ₹"
                    + affordability.getRemainingDisposableCash().toPlainString() + "/month. "
                    + "In our stress test simulations, your resilience grade is " + stressTest.getOverallResilienceGrade() + ".";
            keyObservations.add("Overall Affordability Status: " + affordability.getOverallVerdict());
            relevantCalculations.add("Housing Cost Ratio: " + affordability.getHousingCostRatio().toPlainString() + "%");
            relevantCalculations.add("Remaining Disposable: ₹" + affordability.getRemainingDisposableCash().toPlainString());
        }

        response.setAnswer(answer);
        response.setKeyObservations(keyObservations);
        response.setRelevantCalculations(relevantCalculations);

        return response;
    }

    private String determineVerdict(SingleAffordabilityResponseDto affordability, HousingStressTestResponseDto stressTest) {
        String stressGrade = stressTest.getOverallResilienceGrade();
        String monthlyStatus = affordability.getMonthlyAffordabilityStatus();
        String moveInStatus = affordability.getMoveInAffordabilityStatus();

        if ("CRITICAL_DEFICIT".equals(stressGrade) || "SEVERE_BURDEN".equals(monthlyStatus) || "INSUFFICIENT_FUNDS".equals(moveInStatus)) {
            return "CRITICAL_DEFICIT";
        }
        if ("HIGH_RISK".equals(stressGrade) || "HIGH_DRAIN".equals(moveInStatus) || "STRETCHED".equals(monthlyStatus)) {
            return "HIGH_RISK";
        }
        if ("MODERATELY_VULNERABLE".equals(stressGrade) || "MODERATE".equals(monthlyStatus) || "MODERATE_DRAIN".equals(moveInStatus)) {
            return "PROCEED_WITH_CAUTION";
        }
        return "RECOMMENDED";
    }

    private String buildDiagnosisSummary(
            PropertyFinancialProfileDto property,
            UserFinancialContextDto userProfile,
            SingleAffordabilityResponseDto affordability,
            HousingStressTestResponseDto stressTest,
            String verdict
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("Comprehensive lease evaluation for ").append(property.getPropertyTitle() != null ? property.getPropertyTitle() : "Target Property")
                .append(" in ").append(property.getLocality() != null ? property.getLocality() : "the target locality")
                .append(". Base monthly rent of ₹").append(property.getMonthlyRent().toPlainString())
                .append(" represents ").append(affordability.getRentToIncomeRatio().toPlainString()).append("% of net take-home earnings (₹")
                .append(userProfile.getMonthlyIncome().toPlainString()).append("). ");

        if ("RECOMMENDED".equals(verdict)) {
            sb.append("The lease presents a healthy financial fit across both recurring cash flow and capital reserves.");
        } else if ("PROCEED_WITH_CAUTION".equals(verdict)) {
            sb.append("The lease is feasible but exhibits sensitivity to cost inflation or annual renewal hikes.");
        } else if ("HIGH_RISK".equals(verdict)) {
            sb.append("High financial vulnerability detected. Entering this lease significantly constrains savings and emergency buffers.");
        } else {
            sb.append("CRITICAL: Entering this lease creates an immediate structural deficit or consumes capital reserves below safe thresholds.");
        }

        return sb.toString();
    }

    private String buildCashFlowAnalysis(UserFinancialContextDto userProfile, SingleAffordabilityResponseDto affordability) {
        return "Total recurring housing commitments sum to ₹" + affordability.getTotalMonthlyHousingOutflow().toPlainString()
                + "/month (Rent: ₹" + affordability.getProperty().getMonthlyRent().toPlainString()
                + ", Maintenance: ₹" + affordability.getProperty().getMaintenanceCharges().toPlainString()
                + ", Utilities & Commute: ₹" + affordability.getProperty().getUtilityExpenses().add(affordability.getProperty().getCommuteExpenses()).toPlainString()
                + "). Combined with non-housing living expenses of ₹" + userProfile.getNonHousingLivingExpenses().toPlainString()
                + ", total monthly outflows reach ₹" + affordability.getTotalMonthlyExpenses().toPlainString()
                + " (" + affordability.getTotalExpenseRatio().toPlainString() + "% of income). "
                + "Net remaining disposable cash is ₹" + affordability.getRemainingDisposableCash().toPlainString() + "/month, "
                + (affordability.getMonthlySavingsDelta().compareTo(BigDecimal.ZERO) >= 0
                ? "exceeding your monthly savings target by ₹" + affordability.getMonthlySavingsDelta().toPlainString() + "."
                : "falling short of your monthly savings target by ₹" + affordability.getMonthlySavingsDelta().abs().toPlainString() + ".");
    }

    private String buildMoveInAnalysis(PropertyFinancialProfileDto property, UserFinancialContextDto userProfile, SingleAffordabilityResponseDto affordability) {
        StringBuilder sb = new StringBuilder();
        sb.append("Upfront move-in capital totals ₹").append(affordability.getTotalMoveInCost().toPlainString())
                .append(", comprising security deposit of ₹").append(affordability.getSecurityDeposit().toPlainString())
                .append(" (").append(affordability.getSecurityDeposit().divide(property.getMonthlyRent(), 1, java.math.RoundingMode.HALF_UP).toPlainString()).append(" months rent), ")
                .append("first month rent of ₹").append(affordability.getFirstMonthRent().toPlainString())
                .append(", brokerage of ₹").append(affordability.getBrokerageFee().toPlainString())
                .append(", and moving/setup expenses of ₹").append(affordability.getMovingAndSetupCosts().toPlainString()).append(". ");
        if (affordability.getMoveInDrainPercentage() != null && affordability.getRemainingSavingsAfterMoveIn() != null) {
            sb.append("This outlay drains ").append(affordability.getMoveInDrainPercentage().toPlainString()).append("% of available liquid savings, ")
                    .append("leaving a post-move-in emergency buffer of ₹").append(affordability.getRemainingSavingsAfterMoveIn().toPlainString())
                    .append(" (").append(affordability.getPostMoveInEmergencyRunwayMonths() != null ? affordability.getPostMoveInEmergencyRunwayMonths().toPlainString() : "0.0").append(" months of living expenses).");
        } else {
            sb.append("Liquid savings was not specified, so upfront capital drain and post-move-in emergency runway cannot be determined.");
        }
        return sb.toString();
    }

    private String buildStressTestAnalysis(HousingStressTestResponseDto stressTest) {
        StressScenarioResultDto incomeShock = stressTest.getIncomeShockScenario();
        StressScenarioResultDto rentShock = stressTest.getRentEscalationScenario();
        StressScenarioResultDto compound = stressTest.getCompoundCrisisScenario();

        return "Under simulated stress: 1) A 15% income drop reduces disposable income to ₹"
                + incomeShock.getStressedDisposableIncome().toPlainString() + "/month (housing absorbs "
                + incomeShock.getHousingCostToIncomeRatio().toPlainString() + "% of earnings). "
                + "2) A 10% lease renewal escalation reduces monthly cash buffer by ₹"
                + rentShock.getDisposableIncomeDelta().abs().toPlainString() + ". "
                + "3) In a combined crisis (income -15%, rent +10%, utilities +20%), disposable cash is ₹"
                + compound.getStressedDisposableIncome().toPlainString() + "/month with emergency runway of "
                + (compound.getEmergencyFundRunwayMonths() != null ? compound.getEmergencyFundRunwayMonths().toPlainString() + " months" : "minimal reserves")
                + ". Overall resilience is rated " + stressTest.getOverallResilienceGrade() + ".";
    }

    private List<String> extractRiskFactors(SingleAffordabilityResponseDto affordability, HousingStressTestResponseDto stressTest) {
        List<String> risks = new ArrayList<>();
        if (affordability.getHousingCostRatio().compareTo(new BigDecimal("35.0")) > 0) {
            risks.add("Housing cost ratio (" + affordability.getHousingCostRatio().toPlainString() + "%) exceeds recommended 30% financial guideline.");
        }
        if (affordability.getMoveInDrainPercentage() != null && affordability.getMoveInDrainPercentage().compareTo(new BigDecimal("50.0")) > 0) {
            risks.add("Move-in capital drains " + affordability.getMoveInDrainPercentage().toPlainString() + "% of liquid reserves, creating immediate liquidity exposure.");
        }
        if (stressTest.getCompoundCrisisScenario().getStressedDisposableIncome().compareTo(BigDecimal.ZERO) < 0) {
            risks.add("Compound economic disruption forces negative monthly cash flow (deficit of ₹"
                    + stressTest.getCompoundCrisisScenario().getStressedDisposableIncome().abs().toPlainString() + "/month).");
        }
        if (affordability.getMonthlySavingsDelta().compareTo(BigDecimal.ZERO) < 0) {
            risks.add("Monthly savings target will be missed by ₹" + affordability.getMonthlySavingsDelta().abs().toPlainString() + " under baseline conditions.");
        }
        if (risks.isEmpty()) {
            risks.add("No critical financial risks identified under baseline assumptions.");
        }
        return risks;
    }

    private List<String> buildNegotiationPoints(
            PropertyFinancialProfileDto property,
            SingleAffordabilityResponseDto affordability,
            HousingStressTestResponseDto stressTest
    ) {
        List<String> points = new ArrayList<>();
        BigDecimal rent = property.getMonthlyRent();

        // Deposit negotiation
        if (affordability.getSecurityDeposit().compareTo(rent.multiply(new BigDecimal("3.0"))) > 0) {
            points.add("Security deposit is currently "
                    + affordability.getSecurityDeposit().divide(rent, 1, java.math.RoundingMode.HALF_UP).toPlainString()
                    + " months rent. In major metropolitan areas, standard practice can be negotiated down to 2–3 months (saving ₹"
                    + affordability.getSecurityDeposit().subtract(rent.multiply(new BigDecimal("3.0"))).toPlainString() + " upfront).");
        }

        // Escalation clause cap
        points.add("Demand an explicit clause capping annual lease escalation at 5% instead of the standard 10%, protecting against the simulated ₹"
                + stressTest.getRentEscalationScenario().getDisposableIncomeDelta().abs().toPlainString() + "/month renewal erosion.");

        // Maintenance inclusion
        if (property.getMaintenanceCharges().compareTo(BigDecimal.ZERO) > 0) {
            points.add("Negotiate for society maintenance (₹" + property.getMaintenanceCharges().toPlainString() + "/month) to be bundled into base rent.");
        }

        // Tenure lock
        points.add("Offer a 24-month lease tenure with a 12-month lock-in in exchange for a ₹1,500–₹2,500/month rent concession.");

        return points;
    }

    private List<String> buildActionPlan(String verdict, SingleAffordabilityResponseDto affordability, HousingStressTestResponseDto stressTest) {
        List<String> plan = new ArrayList<>();
        if ("CRITICAL_DEFICIT".equals(verdict) || "HIGH_RISK".equals(verdict)) {
            plan.add("Look for properties with monthly rent capped at ₹"
                    + affordability.getProperty().getMonthlyRent().multiply(new BigDecimal("0.85")).setScale(0, java.math.RoundingMode.HALF_UP).toPlainString()
                    + " to secure a durable cash-flow margin.");
            plan.add("Do not sign a lease until at least 4 months of post-move-in living expenses remain in untouched liquid savings.");
            plan.add("Review and trim non-housing living expenditures to build up baseline cash buffer.");
        } else {
            plan.add("Maintain an automated monthly transfer of ₹" + affordability.getMonthlySavingsTarget().toPlainString() + " into an emergency liquid instrument.");
            plan.add("Confirm all utility and maintenance meters are zeroed before signing the handover inspection report.");
            plan.add("Review emergency fund runway annually to ensure it stays above the 4-month minimum safety mark.");
        }
        return plan;
    }
}
