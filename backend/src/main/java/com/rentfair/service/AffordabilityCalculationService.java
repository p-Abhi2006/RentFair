package com.rentfair.service;

import com.rentfair.dto.finance.*;
import com.rentfair.exception.InvalidFinancialInputException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * Evaluates rental property affordability across two distinct dimensions:
 * 1. Monthly Recurring Cash-Flow Affordability (Rent + Maintenance + Commute vs Net Income)
 * 2. Upfront Move-In Capital Drain (Security Deposit + Brokerage vs Liquid Bank Savings)
 */
@Service
public class AffordabilityCalculationService {

    private static final BigDecimal HUNDRED = new BigDecimal("100.00");
    private static final BigDecimal MONTHS_IN_YEAR = new BigDecimal("12");
    private static final BigDecimal DEFAULT_DEPOSIT_MULTIPLIER = new BigDecimal("3.0"); // 3 months rent default

    public SingleAffordabilityResponseDto evaluateProperty(SingleAffordabilityRequestDto request) {
        if (request == null) {
            throw new InvalidFinancialInputException("Affordability request cannot be null.");
        }
        return evaluateProperty(request.getProperty(), request.getUserProfile());
    }

    public SingleAffordabilityResponseDto evaluateProperty(PropertyFinancialProfileDto property,
                                                          UserFinancialContextDto userProfile) {
        validatePropertyAndUser(property, userProfile);

        BigDecimal income = userProfile.getMonthlyIncome().setScale(2, RoundingMode.HALF_UP);
        BigDecimal livingExpenses = userProfile.getNonHousingLivingExpenses().setScale(2, RoundingMode.HALF_UP);
        BigDecimal savingsTarget = userProfile.getMonthlySavingsTarget().setScale(2, RoundingMode.HALF_UP);
        BigDecimal currentSavings = userProfile.getCurrentSavings() != null
                ? userProfile.getCurrentSavings().setScale(2, RoundingMode.HALF_UP)
                : null;

        BigDecimal rent = property.getMonthlyRent().setScale(2, RoundingMode.HALF_UP);
        BigDecimal maintenance = property.getMaintenanceCharges().setScale(2, RoundingMode.HALF_UP);
        BigDecimal utilities = property.getUtilityExpenses().setScale(2, RoundingMode.HALF_UP);
        BigDecimal commute = property.getCommuteExpenses().setScale(2, RoundingMode.HALF_UP);
        BigDecimal otherHousing = property.getOtherHousingExpenses().setScale(2, RoundingMode.HALF_UP);

        // --- 1. Monthly Recurring Dimensions ---
        BigDecimal totalHousingOutflow = rent.add(maintenance).add(utilities).add(commute).add(otherHousing);
        BigDecimal totalMonthlyExpenses = livingExpenses.add(totalHousingOutflow);
        BigDecimal remainingDisposableCash = income.subtract(totalMonthlyExpenses);
        BigDecimal monthlySavingsDelta = remainingDisposableCash.subtract(savingsTarget);

        // Ratios
        BigDecimal rentToIncomeRatio = rent.multiply(HUNDRED).divide(income, 1, RoundingMode.HALF_UP);
        BigDecimal housingCostRatio = totalHousingOutflow.multiply(HUNDRED).divide(income, 1, RoundingMode.HALF_UP);
        BigDecimal totalExpenseRatio = totalMonthlyExpenses.multiply(HUNDRED).divide(income, 1, RoundingMode.HALF_UP);

        // Monthly Status
        String monthlyStatus;
        String monthlySummary;
        if (remainingDisposableCash.compareTo(BigDecimal.ZERO) < 0 || housingCostRatio.compareTo(new BigDecimal("50.0")) > 0) {
            monthlyStatus = "SEVERE_BURDEN";
            monthlySummary = "Total monthly expenses exceed income, or housing alone consumes >50% of your earnings. Entering this lease will result in monthly cash burn.";
        } else if (housingCostRatio.compareTo(new BigDecimal("40.0")) > 0 || monthlySavingsDelta.compareTo(BigDecimal.ZERO) < 0) {
            monthlyStatus = "STRETCHED";
            if (monthlySavingsDelta.compareTo(BigDecimal.ZERO) < 0) {
                monthlySummary = "Housing costs consume " + housingCostRatio.toPlainString() + "% of income. You will miss your monthly savings target by ₹" + monthlySavingsDelta.abs().toPlainString() + ".";
            } else {
                monthlySummary = "Housing costs consume " + housingCostRatio.toPlainString() + "% of income, leaving minimal safety margin for lifestyle and emergencies.";
            }
        } else if (housingCostRatio.compareTo(new BigDecimal("30.0")) > 0) {
            monthlyStatus = "MODERATE";
            monthlySummary = "Housing outflow is slightly elevated at " + housingCostRatio.toPlainString() + "% of income, but overall cash flow remains positive.";
        } else {
            monthlyStatus = "COMFORTABLE";
            monthlySummary = "Comfortable cash-flow profile. Housing takes only " + housingCostRatio.toPlainString() + "% of income, leaving ₹" + remainingDisposableCash.toPlainString() + "/month free cash flow.";
        }

        // --- 2. Upfront Move-In Capital Drain ---
        BigDecimal securityDeposit = property.getSecurityDeposit() != null
                ? property.getSecurityDeposit().setScale(2, RoundingMode.HALF_UP)
                : rent.multiply(DEFAULT_DEPOSIT_MULTIPLIER).setScale(2, RoundingMode.HALF_UP);
        BigDecimal firstMonthRent = rent;
        BigDecimal brokerage = property.getBrokerageFee().setScale(2, RoundingMode.HALF_UP);
        BigDecimal movingCosts = property.getMovingAndSetupCosts().setScale(2, RoundingMode.HALF_UP);

        BigDecimal totalMoveInCost = securityDeposit.add(firstMonthRent).add(brokerage).add(movingCosts);
        BigDecimal remainingSavingsAfterMoveIn = null;
        BigDecimal moveInDrainPercentage = null;
        BigDecimal postMoveInRunwayMonths = null;
        String moveInStatus;
        String moveInSummary;

        boolean isDepositEstimated = property.getSecurityDeposit() == null;
        if (currentSavings != null) {
            remainingSavingsAfterMoveIn = currentSavings.subtract(totalMoveInCost);

            if (currentSavings.compareTo(BigDecimal.ZERO) > 0) {
                moveInDrainPercentage = totalMoveInCost.multiply(HUNDRED).divide(currentSavings, 1, RoundingMode.HALF_UP);
            } else {
                moveInDrainPercentage = totalMoveInCost.compareTo(BigDecimal.ZERO) > 0
                        ? new BigDecimal("100.0")
                        : BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
            }

            if (totalMonthlyExpenses.compareTo(BigDecimal.ZERO) > 0 && remainingSavingsAfterMoveIn.compareTo(BigDecimal.ZERO) > 0) {
                postMoveInRunwayMonths = remainingSavingsAfterMoveIn.divide(totalMonthlyExpenses, 1, RoundingMode.HALF_UP);
            } else {
                postMoveInRunwayMonths = BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
            }

            if (remainingSavingsAfterMoveIn.compareTo(BigDecimal.ZERO) < 0) {
                moveInStatus = "INSUFFICIENT_FUNDS";
                moveInSummary = "Upfront cash requirements (₹" + totalMoveInCost.toPlainString() + ") exceed your liquid savings by ₹" + remainingSavingsAfterMoveIn.abs().toPlainString() + ". You cannot sign this lease without borrowing.";
            } else if (moveInDrainPercentage.compareTo(new BigDecimal("80.0")) > 0 || postMoveInRunwayMonths.compareTo(new BigDecimal("1.0")) < 0) {
                moveInStatus = "HIGH_DRAIN";
                moveInSummary = "Move-in wipes out " + moveInDrainPercentage.toPlainString() + "% of your liquid savings, dropping your emergency buffer to " + postMoveInRunwayMonths.toPlainString() + " months.";
            } else if (moveInDrainPercentage.compareTo(new BigDecimal("50.0")) > 0 || postMoveInRunwayMonths.compareTo(new BigDecimal("3.0")) < 0) {
                moveInStatus = "MODERATE_DRAIN";
                moveInSummary = "Move-in consumes " + moveInDrainPercentage.toPlainString() + "% of liquid savings, leaving a moderate buffer of " + postMoveInRunwayMonths.toPlainString() + " months.";
            } else {
                moveInStatus = "WELL_FUNDED";
                moveInSummary = "Healthy liquidity. You retain ₹" + remainingSavingsAfterMoveIn.toPlainString() + " in reserve (" + postMoveInRunwayMonths.toPlainString() + " months runway) after all move-in costs.";
            }
        } else {
            moveInStatus = "UNAVAILABLE";
            moveInSummary = "Liquid savings was not specified. Upfront move-in cost is ₹" + totalMoveInCost.toPlainString()
                    + (isDepositEstimated ? " (including an estimated 3× monthly rent standard security deposit)" : "")
                    + ", but savings depletion and emergency runway cannot be calculated.";
        }

        // --- 3. Overall Synthesized Verdict ---
        String overallVerdict;
        String verdictSummary;
        List<String> insights = new ArrayList<>();

        if ("SEVERE_BURDEN".equals(monthlyStatus) || "INSUFFICIENT_FUNDS".equals(moveInStatus)) {
            overallVerdict = "HIGH_RISK";
            verdictSummary = "This property poses serious financial danger. Either ongoing monthly commitments cause cash deficits or upfront move-in capital exceeds liquid assets.";
        } else if ("STRETCHED".equals(monthlyStatus) || "HIGH_DRAIN".equals(moveInStatus)) {
            overallVerdict = "PROCEED_WITH_CAUTION";
            verdictSummary = "Feasible, but financially tight. This lease will strain your savings rate or leave your emergency cushion fragile for the first 6–12 months.";
        } else {
            overallVerdict = "RECOMMENDED";
            verdictSummary = "Financially sound property. Meets sustainable recurring housing ratios and preserves a healthy liquid savings buffer.";
        }

        // Actionable Insights
        insights.add("Monthly Outflow: Rent is ₹" + rent.toPlainString() + ", but total monthly housing commitment reaches ₹" + totalHousingOutflow.toPlainString() + " after maintenance and utilities.");
        String depositLabel = isDepositEstimated
                ? "Est. Deposit: ₹" + securityDeposit.toPlainString() + " [estimated 3× rent standard]"
                : "Deposit: ₹" + securityDeposit.toPlainString();
        insights.add("Move-in Capital: Requires ₹" + totalMoveInCost.toPlainString() + " in day-one cash (" + depositLabel + ", 1st Month: ₹" + firstMonthRent.toPlainString() + ").");
        if (monthlySavingsDelta.compareTo(BigDecimal.ZERO) >= 0 && savingsTarget.compareTo(BigDecimal.ZERO) > 0) {
            insights.add("Savings Target Met: You can achieve your ₹" + savingsTarget.toPlainString() + "/month goal with ₹" + monthlySavingsDelta.toPlainString() + " surplus.");
        } else if (monthlySavingsDelta.compareTo(BigDecimal.ZERO) < 0) {
            insights.add("Savings Deficit: Renting here creates a monthly savings shortfall of ₹" + monthlySavingsDelta.abs().toPlainString() + " against your goal.");
        }
        if (postMoveInRunwayMonths != null && postMoveInRunwayMonths.compareTo(new BigDecimal("3.0")) < 0) {
            insights.add("Low Emergency Buffer: Post-move liquid reserves cover only " + postMoveInRunwayMonths.toPlainString() + " months of living expenses.");
        }

        // Assemble DTO
        SingleAffordabilityResponseDto response = new SingleAffordabilityResponseDto();
        response.setProperty(property);
        response.setUserProfile(userProfile);
        response.setTotalMonthlyHousingOutflow(totalHousingOutflow);
        response.setNonHousingLivingExpenses(livingExpenses);
        response.setTotalMonthlyExpenses(totalMonthlyExpenses);
        response.setRemainingDisposableCash(remainingDisposableCash);
        response.setMonthlySavingsTarget(savingsTarget);
        response.setMonthlySavingsDelta(monthlySavingsDelta);
        response.setRentToIncomeRatio(rentToIncomeRatio);
        response.setHousingCostRatio(housingCostRatio);
        response.setTotalExpenseRatio(totalExpenseRatio);
        response.setMonthlyAffordabilityStatus(monthlyStatus);
        response.setMonthlyStatusSummary(monthlySummary);
        response.setSecurityDeposit(securityDeposit);
        response.setFirstMonthRent(firstMonthRent);
        response.setBrokerageFee(brokerage);
        response.setMovingAndSetupCosts(movingCosts);
        response.setTotalMoveInCost(totalMoveInCost);
        response.setCurrentLiquidSavings(currentSavings);
        response.setRemainingSavingsAfterMoveIn(remainingSavingsAfterMoveIn);
        response.setMoveInDrainPercentage(moveInDrainPercentage);
        response.setPostMoveInEmergencyRunwayMonths(postMoveInRunwayMonths);
        response.setMoveInAffordabilityStatus(moveInStatus);
        response.setMoveInStatusSummary(moveInSummary);
        response.setOverallVerdict(overallVerdict);
        response.setVerdictSummary(verdictSummary);
        response.setActionableInsights(insights);

        return response;
    }

    public MultiPropertyComparisonResponseDto compareProperties(MultiPropertyComparisonRequestDto request) {
        if (request == null) {
            throw new InvalidFinancialInputException("Comparison request cannot be null.");
        }
        if (request.getProperties() == null || request.getProperties().isEmpty()) {
            throw new InvalidFinancialInputException("At least one property must be provided for comparison.");
        }
        if (request.getProperties().size() > 4) {
            throw new InvalidFinancialInputException("Comparison supports a maximum of 4 rental properties.");
        }
        if (request.getUserProfile() == null) {
            throw new InvalidFinancialInputException("User financial context is required for property comparison.");
        }

        List<SingleAffordabilityResponseDto> evaluations = new ArrayList<>();
        Map<String, BigDecimal> monthlyOutflowRankings = new LinkedHashMap<>();
        Map<String, BigDecimal> moveInCostRankings = new LinkedHashMap<>();
        Map<String, BigDecimal> annualCostRankings = new LinkedHashMap<>();

        for (int i = 0; i < request.getProperties().size(); i++) {
            PropertyFinancialProfileDto p = request.getProperties().get(i);
            if (p.getPropertyId() == null || p.getPropertyId().trim().isEmpty()) {
                p.setPropertyId("prop-" + (i + 1));
            }
            if (p.getPropertyTitle() == null || p.getPropertyTitle().trim().isEmpty()) {
                p.setPropertyTitle("Property " + (i + 1) + (p.getLocality() != null ? " (" + p.getLocality() + ")" : ""));
            }

            SingleAffordabilityResponseDto evaluated = evaluateProperty(p, request.getUserProfile());
            evaluations.add(evaluated);

            String label = p.getPropertyTitle();
            monthlyOutflowRankings.put(label, evaluated.getTotalMonthlyHousingOutflow());
            moveInCostRankings.put(label, evaluated.getTotalMoveInCost());
            BigDecimal annualHousingCost = evaluated.getTotalMonthlyHousingOutflow().multiply(MONTHS_IN_YEAR);
            annualCostRankings.put(label, annualHousingCost);
        }

        // Rank properties to find the best financial choice
        // Criteria: Highest overall recommendation priority (RECOMMENDED > PROCEED_WITH_CAUTION > HIGH_RISK),
        // then lowest total monthly housing outflow, then lowest move-in cost.
        SingleAffordabilityResponseDto best = evaluations.stream()
                .min(Comparator
                        .comparingInt(this::getVerdictPriority)
                        .thenComparing(SingleAffordabilityResponseDto::getTotalMonthlyHousingOutflow)
                        .thenComparing(SingleAffordabilityResponseDto::getTotalMoveInCost)
                )
                .orElse(evaluations.get(0));

        // Comparative Insights
        List<String> insights = new ArrayList<>();
        if (evaluations.size() > 1) {
            SingleAffordabilityResponseDto lowestMonthly = evaluations.stream()
                    .min(Comparator.comparing(SingleAffordabilityResponseDto::getTotalMonthlyHousingOutflow))
                    .orElse(best);
            SingleAffordabilityResponseDto highestMonthly = evaluations.stream()
                    .max(Comparator.comparing(SingleAffordabilityResponseDto::getTotalMonthlyHousingOutflow))
                    .orElse(best);

            BigDecimal monthlyDiff = highestMonthly.getTotalMonthlyHousingOutflow().subtract(lowestMonthly.getTotalMonthlyHousingOutflow());
            BigDecimal annualDiff = monthlyDiff.multiply(MONTHS_IN_YEAR);

            if (monthlyDiff.compareTo(BigDecimal.ZERO) > 0) {
                insights.add("Annual Savings Opportunity: Choosing '" + lowestMonthly.getProperty().getPropertyTitle() + "' over '" + highestMonthly.getProperty().getPropertyTitle() + "' saves ₹" + annualDiff.toPlainString() + " per year (₹" + monthlyDiff.toPlainString() + "/month).");
            }

            SingleAffordabilityResponseDto lowestMoveIn = evaluations.stream()
                    .min(Comparator.comparing(SingleAffordabilityResponseDto::getTotalMoveInCost))
                    .orElse(best);
            SingleAffordabilityResponseDto highestMoveIn = evaluations.stream()
                    .max(Comparator.comparing(SingleAffordabilityResponseDto::getTotalMoveInCost))
                    .orElse(best);

            BigDecimal moveInDiff = highestMoveIn.getTotalMoveInCost().subtract(lowestMoveIn.getTotalMoveInCost());
            if (moveInDiff.compareTo(BigDecimal.ZERO) > 0) {
                insights.add("Upfront Capital Difference: Move-in capital varies by ₹" + moveInDiff.toPlainString() + " between the compared listings.");
            }
        }

        String rationale = "Selected '" + best.getProperty().getPropertyTitle() + "' as the best financial choice because it offers the lowest total monthly housing burden (₹" + best.getTotalMonthlyHousingOutflow().toPlainString() + "/month) with a " + best.getOverallVerdict() + " risk profile.";

        MultiPropertyComparisonResponseDto response = new MultiPropertyComparisonResponseDto();
        response.setEvaluatedProperties(evaluations);
        response.setBestChoicePropertyId(best.getProperty().getPropertyId());
        response.setBestChoicePropertyTitle(best.getProperty().getPropertyTitle());
        response.setBestChoiceRationale(rationale);
        response.setMonthlyOutflowRankings(monthlyOutflowRankings);
        response.setMoveInCostRankings(moveInCostRankings);
        response.setAnnualCostRankings(annualCostRankings);
        response.setComparativeInsights(insights);

        return response;
    }

    private int getVerdictPriority(SingleAffordabilityResponseDto dto) {
        if ("RECOMMENDED".equals(dto.getOverallVerdict())) return 1;
        if ("PROCEED_WITH_CAUTION".equals(dto.getOverallVerdict())) return 2;
        return 3;
    }

    private void validatePropertyAndUser(PropertyFinancialProfileDto property, UserFinancialContextDto userProfile) {
        if (property == null) {
            throw new InvalidFinancialInputException("Property financial profile cannot be null.");
        }
        if (property.getMonthlyRent() == null || property.getMonthlyRent().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidFinancialInputException("Property monthly rent must be strictly greater than zero.");
        }
        if (property.getMonthlyRent().setScale(2, RoundingMode.HALF_UP).compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidFinancialInputException("Property monthly rent must be at least 0.01 after currency rounding.");
        }
        if (property.getMaintenanceCharges().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Maintenance charges cannot be negative.");
        }
        if (property.getUtilityExpenses().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Utility expenses cannot be negative.");
        }
        if (property.getCommuteExpenses().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Commute expenses cannot be negative.");
        }
        if (property.getOtherHousingExpenses().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Other recurring housing expenses cannot be negative.");
        }
        if (property.getSecurityDeposit() != null && property.getSecurityDeposit().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Security deposit cannot be negative.");
        }
        if (property.getBrokerageFee().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Brokerage fee cannot be negative.");
        }
        if (property.getMovingAndSetupCosts().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Moving costs cannot be negative.");
        }

        if (userProfile == null) {
            throw new InvalidFinancialInputException("User financial context cannot be null.");
        }
        if (userProfile.getMonthlyIncome() == null || userProfile.getMonthlyIncome().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidFinancialInputException("Monthly income must be strictly greater than zero.");
        }
        if (userProfile.getMonthlyIncome().setScale(2, RoundingMode.HALF_UP).compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidFinancialInputException("Monthly income must be at least 0.01 after currency rounding.");
        }
        if (userProfile.getNonHousingLivingExpenses().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Non-housing living expenses cannot be negative.");
        }
        if (userProfile.getMonthlySavingsTarget().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Monthly savings target cannot be negative.");
        }
        if (userProfile.getCurrentSavings() != null && userProfile.getCurrentSavings().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFinancialInputException("Current savings cannot be negative.");
        }
    }
}
