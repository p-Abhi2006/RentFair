import type {
  AiDiagnosisResponse,
  AiQnaResponse,
  HousingBudgetRequest,
  HousingBudgetResponse,
  HousingStressTestResponse,
  MultiPropertyComparisonResponse,
  PropertyFinancialProfile,
  SingleAffordabilityResponse,
  UserFinancialContext,
} from '../types/finance.ts';
import type { LocationComparisonResponse, RentalListing } from '../types/rental.ts';
import {
  buildAdvisorContextFingerprint,
  DEFAULT_CUSTOM_STRESS_PARAMS,
  type CustomStressParams,
} from './advisorState.ts';

export interface QnaEntry {
  question: string;
  response: AiQnaResponse | null;
  isLoading: boolean;
  error: string | null;
  askedAt: string;
}

export interface FinancialSessionState {
  budgetForm: HousingBudgetRequest;
  budgetResult: HousingBudgetResponse | null;
  userProfile: UserFinancialContext;
}

export interface AdvisorSessionState {
  activeTab: 'diagnosis' | 'stress' | 'qna';
  property: PropertyFinancialProfile | null;
  diagnosis: AiDiagnosisResponse | null;
  diagnosisFingerprint: string | null;
  diagnosisError: string | null;
  lastDiagnosisFocus: string | undefined;
  stressTest: HousingStressTestResponse | null;
  stressTestFingerprint: string | null;
  stressError: string | null;
  selectedStressScenarioId: string;
  showCustomStressControls: boolean;
  customStressParams: CustomStressParams;
  lastSubmittedStressParams: CustomStressParams | null;
  qnaHistory: QnaEntry[];
  qnaContextFingerprint: string | null;
  qnaDraft: string;
  customFocusArea: string;
  showCalculationProof: boolean;
}

export interface AffordabilitySessionState {
  activeMode: 'single' | 'compare';
  singleProperty: PropertyFinancialProfile;
  singleResult: SingleAffordabilityResponse | null;
  singleError: string | null;
  comparisonProperties: PropertyFinancialProfile[];
  comparisonResult: MultiPropertyComparisonResponse | null;
  comparisonError: string | null;
}

export interface MarketCompareSessionState {
  selectedLocations: string[];
  locationInput: string;
  bhk: string;
  propertyType: string;
  furnishing: string;
  minArea: string;
  maxArea: string;
  comparisonData: LocationComparisonResponse | null;
  isSampleComparison: boolean;
  error: string | null;
  errorType: 'validation' | 'request' | null;
}

export const INITIAL_BUDGET_FORM: HousingBudgetRequest = {
  monthlyIncome: 0,
  foodExpenses: undefined,
  transportationExpenses: undefined,
  utilityExpenses: undefined,
  debtObligations: undefined,
  otherExpenses: undefined,
  currentSavings: undefined,
  monthlySavingsTarget: undefined,
  customHousingRatioPercentage: 30,
};

export const INITIAL_USER_PROFILE: UserFinancialContext = {
  monthlyIncome: 0,
  nonHousingLivingExpenses: undefined,
  monthlySavingsTarget: undefined,
  currentSavings: undefined,
  customHousingRatioPercentage: 30,
};

export const INITIAL_SINGLE_AFFORDABILITY_PROPERTY: PropertyFinancialProfile = {
  propertyId: 'prop-custom',
  propertyTitle: '',
  locality: '',
  monthlyRent: 0,
  maintenanceCharges: undefined,
  utilityExpenses: undefined,
  commuteExpenses: undefined,
  otherHousingExpenses: undefined,
  securityDeposit: undefined,
  brokerageFee: undefined,
  movingAndSetupCosts: undefined,
};

export const INITIAL_MARKET_COMPARE_LOCATIONS: string[] = [
  'Whitefield',
  'Koramangala',
  'HSR Layout',
  'Indiranagar',
];

export function createInitialFinancialSession(): FinancialSessionState {
  return {
    budgetForm: { ...INITIAL_BUDGET_FORM },
    budgetResult: null,
    userProfile: { ...INITIAL_USER_PROFILE },
  };
}

export function createInitialAdvisorSession(): AdvisorSessionState {
  return {
    activeTab: 'diagnosis',
    property: null,
    diagnosis: null,
    diagnosisFingerprint: null,
    diagnosisError: null,
    lastDiagnosisFocus: undefined,
    stressTest: null,
    stressTestFingerprint: null,
    stressError: null,
    selectedStressScenarioId: 'COMPOUND_CRISIS',
    showCustomStressControls: false,
    customStressParams: { ...DEFAULT_CUSTOM_STRESS_PARAMS },
    lastSubmittedStressParams: null,
    qnaHistory: [],
    qnaContextFingerprint: null,
    qnaDraft: '',
    customFocusArea: '',
    showCalculationProof: false,
  };
}

export function createInitialAffordabilitySession(): AffordabilitySessionState {
  return {
    activeMode: 'single',
    singleProperty: { ...INITIAL_SINGLE_AFFORDABILITY_PROPERTY },
    singleResult: null,
    singleError: null,
    comparisonProperties: [],
    comparisonResult: null,
    comparisonError: null,
  };
}

export function createInitialMarketCompareSession(): MarketCompareSessionState {
  return {
    selectedLocations: [...INITIAL_MARKET_COMPARE_LOCATIONS],
    locationInput: '',
    bhk: '2',
    propertyType: 'all',
    furnishing: 'all',
    minArea: '',
    maxArea: '',
    comparisonData: null,
    isSampleComparison: false,
    error: null,
    errorType: null,
  };
}

const ITEMIZED_EXPENSE_KEYS = [
  'foodExpenses',
  'transportationExpenses',
  'utilityExpenses',
  'debtObligations',
  'otherExpenses',
] as const;

function hasItemizedExpenseDifference(
  prev: HousingBudgetRequest,
  next: HousingBudgetRequest
): boolean {
  return ITEMIZED_EXPENSE_KEYS.some((key) => prev[key] !== next[key]);
}

function sumDefinedItemizedExpenses(budget: HousingBudgetRequest): number | undefined {
  let hasAnyDefined = false;
  let total = 0;

  for (const key of ITEMIZED_EXPENSE_KEYS) {
    const val = budget[key];
    if (val !== undefined && val !== null) {
      hasAnyDefined = true;
      total += val;
    }
  }

  return hasAnyDefined ? total : undefined;
}

/**
 * Derives UserFinancialContext from a HousingBudgetRequest.
 * Only updates nonHousingLivingExpenses from itemized fields when itemized fields
 * are provided or were modified, preserving an existing aggregate value otherwise.
 */
export function deriveUserProfileFromBudget(
  budget: HousingBudgetRequest,
  prevUser?: UserFinancialContext,
  itemizedChanged: boolean = true
): UserFinancialContext {
  const itemizedSum = sumDefinedItemizedExpenses(budget);
  const nonHousingLivingExpenses = itemizedChanged
    ? itemizedSum
    : prevUser?.nonHousingLivingExpenses;

  return {
    monthlyIncome: budget.monthlyIncome,
    nonHousingLivingExpenses,
    monthlySavingsTarget: budget.monthlySavingsTarget,
    currentSavings: budget.currentSavings,
    customHousingRatioPercentage: budget.customHousingRatioPercentage,
  };
}

/**
 * Synchronizes shared scalar fields from UserFinancialContext back to HousingBudgetRequest
 * without fabricating or overwriting itemized expense fields.
 */
export function applyUserProfileToBudget(
  prevBudget: HousingBudgetRequest,
  user: UserFinancialContext
): HousingBudgetRequest {
  return {
    ...prevBudget,
    monthlyIncome: user.monthlyIncome,
    monthlySavingsTarget: user.monthlySavingsTarget,
    currentSavings: user.currentSavings,
    customHousingRatioPercentage: user.customHousingRatioPercentage,
  };
}

function haveSharedBudgetFieldsChanged(
  prevBudget: HousingBudgetRequest,
  nextUser: UserFinancialContext
): boolean {
  return (
    prevBudget.monthlyIncome !== nextUser.monthlyIncome ||
    prevBudget.monthlySavingsTarget !== nextUser.monthlySavingsTarget ||
    prevBudget.currentSavings !== nextUser.currentSavings ||
    prevBudget.customHousingRatioPercentage !== nextUser.customHousingRatioPercentage
  );
}

/**
 * Updates FinancialSessionState from a Housing Budget form change.
 * Always clears stale budgetResult on any form mutation.
 */
export function applyBudgetFormChange(
  prev: FinancialSessionState,
  nextBudgetForm: HousingBudgetRequest,
  nextBudgetResult: HousingBudgetResponse | null = null
): FinancialSessionState {
  const itemizedChanged = hasItemizedExpenseDifference(prev.budgetForm, nextBudgetForm);
  const nextUserProfile = deriveUserProfileFromBudget(
    nextBudgetForm,
    prev.userProfile,
    itemizedChanged
  );

  return {
    budgetForm: nextBudgetForm,
    budgetResult: nextBudgetResult,
    userProfile: nextUserProfile,
  };
}

/**
 * Updates FinancialSessionState from a Rental Affordability or AI Advisor UserFinancialContext change.
 * Never fabricates itemized expenses; invalidates budgetResult if any shared scalar field changed.
 */
export function applyUserProfileChange(
  prev: FinancialSessionState,
  nextUserProfile: UserFinancialContext
): FinancialSessionState {
  const sharedChanged = haveSharedBudgetFieldsChanged(prev.budgetForm, nextUserProfile);
  const nextBudgetForm = applyUserProfileToBudget(prev.budgetForm, nextUserProfile);

  return {
    budgetForm: nextBudgetForm,
    budgetResult: sharedChanged ? null : prev.budgetResult,
    userProfile: nextUserProfile,
  };
}

/**
 * Reconciles AI Advisor session results against the active (property, userProfile) context.
 * Invalidates diagnosis, stressTest, and qnaHistory individually whenever their captured
 * fingerprint no longer matches the current context. Never reassigns an old result to a new fingerprint.
 */
export function reconcileAdvisorSessionForContext(
  session: AdvisorSessionState,
  property: PropertyFinancialProfile | null,
  userProfile: UserFinancialContext
): AdvisorSessionState {
  const currentFingerprint = buildAdvisorContextFingerprint(property, userProfile);

  const diagnosisMatches =
    session.diagnosis !== null &&
    session.diagnosisFingerprint !== null &&
    session.diagnosisFingerprint === currentFingerprint;

  const stressMatches =
    session.stressTest !== null &&
    session.stressTestFingerprint !== null &&
    session.stressTestFingerprint === currentFingerprint;

  const qnaMatches =
    session.qnaContextFingerprint !== null &&
    session.qnaContextFingerprint === currentFingerprint;

  if (
    (session.diagnosis === null || diagnosisMatches) &&
    (session.stressTest === null || stressMatches) &&
    (session.qnaHistory.length === 0 || qnaMatches)
  ) {
    return session;
  }

  return {
    ...session,
    diagnosis: diagnosisMatches ? session.diagnosis : null,
    diagnosisFingerprint: diagnosisMatches ? session.diagnosisFingerprint : null,
    diagnosisError: diagnosisMatches ? session.diagnosisError : null,
    lastDiagnosisFocus: diagnosisMatches ? session.lastDiagnosisFocus : undefined,
    stressTest: stressMatches ? session.stressTest : null,
    stressTestFingerprint: stressMatches ? session.stressTestFingerprint : null,
    stressError: stressMatches ? session.stressError : null,
    lastSubmittedStressParams: stressMatches ? session.lastSubmittedStressParams : null,
    qnaHistory: qnaMatches ? session.qnaHistory : [],
    qnaContextFingerprint: qnaMatches ? session.qnaContextFingerprint : null,
  };
}

export function mapRentalListingToFinancialProfile(
  listing: RentalListing
): PropertyFinancialProfile {
  return {
    propertyId: listing.id,
    propertyTitle: listing.title || listing.locality,
    locality: listing.locality,
    monthlyRent: listing.rentAmount ?? 0,
    maintenanceCharges: undefined,
    utilityExpenses: undefined,
    commuteExpenses: undefined,
    otherHousingExpenses: undefined,
    securityDeposit: listing.depositAmount || undefined,
    brokerageFee: undefined,
    movingAndSetupCosts: undefined,
  };
}

/**
 * Applies a newly piped RentalListing to the Advisor session and invalidates stale results
 * if the resulting context fingerprint changed.
 */
export function applyPipedListingToAdvisorSession(
  session: AdvisorSessionState,
  listing: RentalListing,
  userProfile: UserFinancialContext
): AdvisorSessionState {
  const mappedProperty = mapRentalListingToFinancialProfile(listing);
  const nextSession: AdvisorSessionState = {
    ...session,
    property: mappedProperty,
  };
  return reconcileAdvisorSessionForContext(nextSession, mappedProperty, userProfile);
}

/**
 * Applies a newly piped RentalListing to the Rental Affordability session,
 * switching to single-property mode and clearing stale singleResult/singleError.
 */
export function applyPipedListingToAffordabilitySession(
  session: AffordabilitySessionState,
  listing: RentalListing
): AffordabilitySessionState {
  return {
    ...session,
    activeMode: 'single',
    singleProperty: mapRentalListingToFinancialProfile(listing),
    singleResult: null,
    singleError: null,
  };
}

/**
 * Clears stale affordability evaluation results and error banners when shared
 * financial inputs change, while preserving user-entered properties and mode.
 */
export function invalidateAffordabilityResults(
  session: AffordabilitySessionState
): AffordabilitySessionState {
  return {
    ...session,
    singleResult: null,
    singleError: null,
    comparisonResult: null,
    comparisonError: null,
  };
}
