import { API_BASE_URL } from './rentalService.ts';
import { requestJson } from '../utils/apiClient.ts';
import type {
  HousingBudgetRequest,
  HousingBudgetResponse,
  SingleAffordabilityRequest,
  SingleAffordabilityResponse,
  MultiPropertyComparisonRequest,
  MultiPropertyComparisonResponse,
  UserFinancialContext,
  HousingStressTestRequest,
  HousingStressTestResponse,
  AiDiagnosisRequest,
  AiDiagnosisResponse,
  AiQnaRequest,
  AiQnaResponse,
} from '../types/finance';

export const EMPTY_BUDGET_REQUEST: HousingBudgetRequest = {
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

export const DEFAULT_DEMO_BUDGET_REQUEST: HousingBudgetRequest = {
  monthlyIncome: 95000,
  foodExpenses: 14000,
  transportationExpenses: 6000,
  utilityExpenses: 4500,
  debtObligations: 10000,
  otherExpenses: 5500,
  currentSavings: 220000,
  monthlySavingsTarget: 25000,
  customHousingRatioPercentage: 30,
};

export const EMPTY_USER_PROFILE: UserFinancialContext = {
  monthlyIncome: 0,
  nonHousingLivingExpenses: undefined,
  monthlySavingsTarget: undefined,
  currentSavings: undefined,
  customHousingRatioPercentage: 30,
};

export const DEFAULT_DEMO_USER_CONTEXT: UserFinancialContext = {
  monthlyIncome: 95000,
  nonHousingLivingExpenses: 40000,
  monthlySavingsTarget: 25000,
  currentSavings: 220000,
  customHousingRatioPercentage: 30,
};

export const financeService = {
  /**
   * Calculates housing budget, affordability ceilings, and expense breakdown via Java backend.
   */
  async calculateBudget(
    request: HousingBudgetRequest,
    options?: { signal?: AbortSignal }
  ): Promise<HousingBudgetResponse> {
    return requestJson<HousingBudgetResponse>(
      '/api/v1/finance/budget/calculate',
      {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify(request),
        signal: options?.signal,
      },
      {
        baseUrl: API_BASE_URL,
        serviceLabel: 'Spring Boot financial calculation engine',
        errorPrefix: 'Spring Boot financial engine error',
        fallbackErrorText: 'Budget calculation failed',
        rateLimitContext: 'Housing budget rate limit exceeded',
      }
    );
  },

  /**
   * Evaluates a single property's affordability across recurring cash flow and upfront move-in capital drain.
   */
  async evaluateAffordability(
    request: SingleAffordabilityRequest,
    options?: { signal?: AbortSignal }
  ): Promise<SingleAffordabilityResponse> {
    return requestJson<SingleAffordabilityResponse>(
      '/api/v1/finance/affordability/evaluate',
      {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify(request),
        signal: options?.signal,
      },
      {
        baseUrl: API_BASE_URL,
        serviceLabel: 'Spring Boot affordability engine',
        errorPrefix: 'Spring Boot affordability engine error',
        fallbackErrorText: 'Affordability evaluation failed',
        rateLimitContext: 'Affordability rate limit exceeded',
      }
    );
  },

  /**
   * Compares up to 4 rental properties against a single user financial profile.
   */
  async comparePropertiesAffordability(
    request: MultiPropertyComparisonRequest,
    options?: { signal?: AbortSignal }
  ): Promise<MultiPropertyComparisonResponse> {
    return requestJson<MultiPropertyComparisonResponse>(
      '/api/v1/finance/affordability/compare',
      {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify(request),
        signal: options?.signal,
      },
      {
        baseUrl: API_BASE_URL,
        serviceLabel: 'Spring Boot affordability comparison engine',
        errorPrefix: 'Spring Boot comparison engine error',
        fallbackErrorText: 'Property comparison failed',
        rateLimitContext: 'Property comparison rate limit exceeded',
      }
    );
  },

  /**
   * Executes deterministic multi-scenario housing financial stress simulations (-15% income, +10% rent, +20% expenses, compound).
   */
  async executeStressTest(
    request: HousingStressTestRequest,
    options?: { signal?: AbortSignal }
  ): Promise<HousingStressTestResponse> {
    return requestJson<HousingStressTestResponse>(
      '/api/v1/finance/stress-test',
      {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify(request),
        signal: options?.signal,
      },
      {
        baseUrl: API_BASE_URL,
        serviceLabel: 'Spring Boot stress testing engine',
        errorPrefix: 'Spring Boot stress test engine error',
        fallbackErrorText: 'Stress test simulation failed',
        rateLimitContext: 'Stress testing rate limit exceeded',
      }
    );
  },

  /**
   * Generates a grounded financial diagnosis and strategic lease negotiation evaluation.
   */
  async diagnoseHousing(
    request: AiDiagnosisRequest,
    options?: { signal?: AbortSignal }
  ): Promise<AiDiagnosisResponse> {
    return requestJson<AiDiagnosisResponse>(
      '/api/v1/finance/advisor/diagnose',
      {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify(request),
        signal: options?.signal,
      },
      {
        baseUrl: API_BASE_URL,
        serviceLabel: 'AI Financial Advisor service',
        errorPrefix: 'AI Advisor error',
        fallbackErrorText: 'AI Financial diagnosis failed',
        rateLimitContext: 'AI Advisor rate limit reached (10 queries/min)',
      }
    );
  },

  /**
   * Answers a tenant's natural-language financial question grounded in verified arithmetic.
   */
  async askAdvisor(
    request: AiQnaRequest,
    options?: { signal?: AbortSignal }
  ): Promise<AiQnaResponse> {
    return requestJson<AiQnaResponse>(
      '/api/v1/finance/advisor/ask',
      {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify(request),
        signal: options?.signal,
      },
      {
        baseUrl: API_BASE_URL,
        serviceLabel: 'AI Financial Q&A service',
        errorPrefix: 'AI Advisor error',
        fallbackErrorText: 'AI Financial Q&A failed',
        rateLimitContext: 'AI Advisor rate limit reached (10 queries/min)',
      }
    );
  },
};

