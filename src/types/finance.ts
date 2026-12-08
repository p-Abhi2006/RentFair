export interface HousingBudgetRequest {
  monthlyIncome: number;
  foodExpenses?: number;
  transportationExpenses?: number;
  utilityExpenses?: number;
  debtObligations?: number;
  otherExpenses?: number;
  currentSavings?: number;
  monthlySavingsTarget?: number;
  customHousingRatioPercentage?: number;
}

export interface BudgetTierBreakdown {
  tierName: string;
  percentageOfIncome: number;
  maxMonthlyRent: number;
  remainingMonthlySavings: number;
  description: string;
}

export interface ExpenseBreakdownItem {
  amount: number;
  percentageOfIncome: number;
}

export interface HousingBudgetResponse {
  monthlyIncome: number;
  totalLivingExpenses: number;
  availableDisposableIncome: number;
  recommendedHousingBudget: number;
  totalMonthlyExpenses: number;
  disposableIncomeAfterHousing: number;
  estimatedMonthlySavings: number;
  estimatedAnnualSavings: number;
  monthlySavingsTarget: number;
  savingsTargetShortfallOrSurplus: number;
  rentToIncomeRatio: number;
  totalExpenseRatio: number;
  debtToIncomeRatio: number;
  savingsRatio: number;
  currentSavings: number;
  emergencyFundMonths: number;
  budgetHealthStatus: 'HEALTHY' | 'BALANCED' | 'STRETCHED' | 'DEFICIT' | string;
  healthSummary: string;
  tiers: BudgetTierBreakdown[];
  expenseCategoryBreakdown: Record<string, ExpenseBreakdownItem>;
  actionableInsights: string[];
}

export interface PropertyFinancialProfile {
  propertyId?: string;
  propertyTitle?: string;
  locality?: string;
  monthlyRent: number;
  maintenanceCharges?: number;
  utilityExpenses?: number;
  commuteExpenses?: number;
  otherHousingExpenses?: number;
  securityDeposit?: number;
  brokerageFee?: number;
  movingAndSetupCosts?: number;
}

export interface UserFinancialContext {
  monthlyIncome: number;
  nonHousingLivingExpenses?: number;
  monthlySavingsTarget?: number;
  currentSavings?: number;
  customHousingRatioPercentage?: number;
}

export interface SingleAffordabilityRequest {
  property: PropertyFinancialProfile;
  userProfile: UserFinancialContext;
}

export interface SingleAffordabilityResponse {
  property: PropertyFinancialProfile;
  userProfile: UserFinancialContext;
  totalMonthlyHousingOutflow: number;
  nonHousingLivingExpenses: number;
  totalMonthlyExpenses: number;
  remainingDisposableCash: number;
  monthlySavingsTarget: number;
  monthlySavingsDelta: number;
  rentToIncomeRatio: number;
  housingCostRatio: number;
  totalExpenseRatio: number;
  monthlyAffordabilityStatus: 'COMFORTABLE' | 'MODERATE' | 'STRETCHED' | 'SEVERE_BURDEN' | string;
  monthlyStatusSummary: string;
  securityDeposit: number;
  firstMonthRent: number;
  brokerageFee: number;
  movingAndSetupCosts: number;
  totalMoveInCost: number;
  currentLiquidSavings: number | null;
  remainingSavingsAfterMoveIn: number | null;
  moveInDrainPercentage: number | null;
  postMoveInEmergencyRunwayMonths: number | null;
  moveInAffordabilityStatus: 'WELL_FUNDED' | 'MODERATE_DRAIN' | 'HIGH_DRAIN' | 'INSUFFICIENT_FUNDS' | string;
  moveInStatusSummary: string;
  overallVerdict: 'RECOMMENDED' | 'PROCEED_WITH_CAUTION' | 'HIGH_RISK' | string;
  verdictSummary: string;
  actionableInsights: string[];
}

export interface MultiPropertyComparisonRequest {
  properties: PropertyFinancialProfile[];
  userProfile: UserFinancialContext;
}

export interface MultiPropertyComparisonResponse {
  evaluatedProperties: SingleAffordabilityResponse[];
  bestChoicePropertyId: string;
  bestChoicePropertyTitle: string;
  bestChoiceRationale: string;
  monthlyOutflowRankings: Record<string, number>;
  moveInCostRankings: Record<string, number>;
  annualCostRankings: Record<string, number>;
  comparativeInsights: string[];
}

// ==========================================
// Phase 4: AI Financial Advisor & Stress Test
// ==========================================

export interface StressScenarioResult {
  scenarioId: 'BASELINE' | 'INCOME_DROP_15' | 'RENT_HIKE_10' | 'EXPENSE_INFLATION_20' | 'COMPOUND_CRISIS' | string;
  scenarioName: string;
  description: string;
  shockApplied: string;
  stressedMonthlyIncome: number;
  stressedMonthlyRent: number;
  stressedUtilityAndCommuteExpenses: number;
  stressedTotalHousingOutflow: number;
  nonHousingLivingExpenses: number;
  stressedTotalMonthlyExpenses: number;
  stressedDisposableIncome: number;
  stressedMonthlySavingsCapacity: number;
  savingsTargetMet: boolean;
  savingsShortfallOrSurplus: number;
  disposableIncomeDelta: number;
  disposableIncomeChangePercentage: number;
  rentToIncomeRatio: number;
  housingCostToIncomeRatio: number;
  totalExpenseRatio: number;
  emergencyFundRunwayMonths: number | null;
  runwayAssessment: 'AMPLE' | 'ADEQUATE' | 'VULNERABLE' | 'DEPLETED' | 'UNAVAILABLE' | string;
  activeRiskIndicators: string[];
}

export interface HousingStressTestRequest {
  property: PropertyFinancialProfile;
  userProfile: UserFinancialContext;
  customIncomeReductionPercentage?: number;
  customRentEscalationPercentage?: number;
  customUtilityCommuteInflationPercentage?: number;
}

export interface HousingStressTestResponse {
  property: PropertyFinancialProfile;
  userProfile: UserFinancialContext;
  baselinePosition: StressScenarioResult;
  incomeShockScenario: StressScenarioResult;
  rentEscalationScenario: StressScenarioResult;
  expenseInflationScenario: StressScenarioResult;
  compoundCrisisScenario: StressScenarioResult;
  allScenarios: Record<string, StressScenarioResult>;
  overallResilienceGrade: 'HIGHLY_RESILIENT' | 'MODERATELY_VULNERABLE' | 'HIGH_RISK' | 'CRITICAL_DEFICIT' | string;
  resilienceSummary: string;
  primaryRiskFactors: string[];
  actionableRecommendations: string[];
  calculatedAt: string;
}

export interface AdvisorCalculationReferences {
  monthlyIncome: number;
  monthlyRent: number;
  totalHousingOutflow: number;
  nonHousingLivingExpenses: number;
  totalMonthlyExpenses: number;
  disposableIncome: number;
  monthlySavingsCapacity: number;
  rentToIncomeRatio: number;
  housingCostToIncomeRatio: number;
  totalMoveInCost: number;
  remainingSavingsAfterMoveIn: number | null;
  emergencyRunwayMonths: number | null;
  stressResilienceGrade: string;
  compoundCrisisDisposableIncome: number;
}

export interface AiDiagnosisRequest {
  property: PropertyFinancialProfile;
  userProfile: UserFinancialContext;
  specificFocusArea?: string;
}

export interface AiDiagnosisResponse {
  executiveVerdict: 'RECOMMENDED' | 'PROCEED_WITH_CAUTION' | 'HIGH_RISK' | 'CRITICAL_DEFICIT' | string;
  diagnosisSummary: string;
  cashFlowAnalysis: string;
  moveInDrainAnalysis: string;
  stressTestResilienceAnalysis: string;
  keyRiskFactors: string[];
  tacticalNegotiationPoints: string[];
  actionPlan: string[];
  calculationReferences: AdvisorCalculationReferences;
  provenance: 'GEMINI_AI' | 'RULE_BASED_FALLBACK' | string;
  modelName?: string;
  disclaimer: string;
  generatedAt: string;
}

export interface AiQnaRequest {
  property: PropertyFinancialProfile;
  userProfile: UserFinancialContext;
  question: string;
}

export interface AiQnaResponse {
  question: string;
  answer: string;
  keyObservations: string[];
  relevantCalculations: string[];
  calculationReferences: AdvisorCalculationReferences;
  provenance: 'GEMINI_AI' | 'RULE_BASED_FALLBACK' | string;
  modelName?: string;
  generatedAt: string;
}

