import { API_BASE_URL, ApiConnectionError, ApiRateLimitError } from './rentalService';
import {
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
    let response: Response;
    try {
      response = await fetch(`${API_BASE_URL}/api/v1/finance/budget/calculate`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify(request),
        signal: options?.signal,
      });
    } catch (networkError: any) {
      if (networkError?.name === 'AbortError') {
        throw networkError;
      }
      throw new ApiConnectionError(
        `Cannot connect to Spring Boot financial calculation engine at ${API_BASE_URL}. Ensure the backend service is running.`
      );
    }

    if (!response.ok) {
      const errorJson = await response.json().catch(() => null);
      const errorMsg = errorJson?.message || response.statusText || 'Budget calculation failed';
      throw new Error(`Spring Boot financial engine error (${response.status}): ${errorMsg}`);
    }

    return await response.json();
  },

  /**
   * Evaluates a single property's affordability across recurring cash flow and upfront move-in capital drain.
   */
  async evaluateAffordability(
    request: SingleAffordabilityRequest,
    options?: { signal?: AbortSignal }
  ): Promise<SingleAffordabilityResponse> {
    let response: Response;
    try {
      response = await fetch(`${API_BASE_URL}/api/v1/finance/affordability/evaluate`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify(request),
        signal: options?.signal,
      });
    } catch (networkError: any) {
      if (networkError?.name === 'AbortError') {
        throw networkError;
      }
      throw new ApiConnectionError(
        `Cannot connect to Spring Boot affordability engine at ${API_BASE_URL}. Ensure the backend service is running.`
      );
    }

    if (!response.ok) {
      const errorJson = await response.json().catch(() => null);
      const errorMsg = errorJson?.message || response.statusText || 'Affordability evaluation failed';
      throw new Error(`Spring Boot affordability engine error (${response.status}): ${errorMsg}`);
    }

    return await response.json();
  },

  /**
   * Compares up to 4 rental properties against a single user financial profile.
   */
  async comparePropertiesAffordability(
    request: MultiPropertyComparisonRequest,
    options?: { signal?: AbortSignal }
  ): Promise<MultiPropertyComparisonResponse> {
    let response: Response;
    try {
      response = await fetch(`${API_BASE_URL}/api/v1/finance/affordability/compare`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify(request),
        signal: options?.signal,
      });
    } catch (networkError: any) {
      if (networkError?.name === 'AbortError') {
        throw networkError;
      }
      throw new ApiConnectionError(
        `Cannot connect to Spring Boot affordability comparison engine at ${API_BASE_URL}. Ensure the backend service is running.`
      );
    }

    if (!response.ok) {
      const errorJson = await response.json().catch(() => null);
      const errorMsg = errorJson?.message || response.statusText || 'Property comparison failed';
      throw new Error(`Spring Boot comparison engine error (${response.status}): ${errorMsg}`);
    }

    return await response.json();
  },

  /**
   * Executes deterministic multi-scenario housing financial stress simulations (-15% income, +10% rent, +20% expenses, compound).
   */
  async executeStressTest(
    request: HousingStressTestRequest,
    options?: { signal?: AbortSignal }
  ): Promise<HousingStressTestResponse> {
    let response: Response;
    try {
      response = await fetch(`${API_BASE_URL}/api/v1/finance/stress-test`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify(request),
        signal: options?.signal,
      });
    } catch (networkError: any) {
      if (networkError?.name === 'AbortError') {
        throw networkError;
      }
      throw new ApiConnectionError(
        `Cannot connect to Spring Boot stress testing engine at ${API_BASE_URL}. Ensure the backend service is running.`
      );
    }

    if (!response.ok) {
      if (response.status === 429) {
        const retryAfter = response.headers.get('Retry-After') || '60';
        throw new ApiRateLimitError(`Stress testing rate limit exceeded. Please wait ${retryAfter}s before retrying.`);
      }
      const errorJson = await response.json().catch(() => null);
      const errorMsg = errorJson?.message || response.statusText || 'Stress test simulation failed';
      throw new Error(`Spring Boot stress test engine error (${response.status}): ${errorMsg}`);
    }

    return await response.json();
  },

  /**
   * Generates a grounded financial diagnosis and strategic lease negotiation evaluation.
   */
  async diagnoseHousing(
    request: AiDiagnosisRequest,
    options?: { signal?: AbortSignal }
  ): Promise<AiDiagnosisResponse> {
    let response: Response;
    try {
      response = await fetch(`${API_BASE_URL}/api/v1/finance/advisor/diagnose`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify(request),
        signal: options?.signal,
      });
    } catch (networkError: any) {
      if (networkError?.name === 'AbortError') {
        throw networkError;
      }
      throw new ApiConnectionError(
        `Cannot connect to AI Financial Advisor service at ${API_BASE_URL}. Ensure the backend service is running.`
      );
    }

    if (!response.ok) {
      if (response.status === 429) {
        const retryAfter = response.headers.get('Retry-After') || '60';
        throw new ApiRateLimitError(`AI Advisor rate limit reached (10 queries/min). Please wait ${retryAfter}s before retrying.`);
      }
      const errorJson = await response.json().catch(() => null);
      const errorMsg = errorJson?.message || response.statusText || 'AI Financial diagnosis failed';
      throw new Error(`AI Advisor error (${response.status}): ${errorMsg}`);
    }

    return await response.json();
  },

  /**
   * Answers a tenant's natural-language financial question grounded in verified arithmetic.
   */
  async askAdvisor(
    request: AiQnaRequest,
    options?: { signal?: AbortSignal }
  ): Promise<AiQnaResponse> {
    let response: Response;
    try {
      response = await fetch(`${API_BASE_URL}/api/v1/finance/advisor/ask`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify(request),
        signal: options?.signal,
      });
    } catch (networkError: any) {
      if (networkError?.name === 'AbortError') {
        throw networkError;
      }
      throw new ApiConnectionError(
        `Cannot connect to AI Financial Q&A service at ${API_BASE_URL}. Ensure the backend service is running.`
      );
    }

    if (!response.ok) {
      if (response.status === 429) {
        const retryAfter = response.headers.get('Retry-After') || '60';
        throw new ApiRateLimitError(`AI Advisor rate limit reached (10 queries/min). Please wait ${retryAfter}s before retrying.`);
      }
      const errorJson = await response.json().catch(() => null);
      const errorMsg = errorJson?.message || response.statusText || 'AI Financial Q&A failed';
      throw new Error(`AI Advisor error (${response.status}): ${errorMsg}`);
    }

    return await response.json();
  },
};

