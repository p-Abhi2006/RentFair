import type {
  PropertyFinancialProfile,
  UserFinancialContext,
} from '../types/finance.ts';
import {
  findInvalidOptionalPropertyField,
  findInvalidOptionalUserField,
  isPositiveFinite,
} from './affordabilityState.ts';

export interface CustomStressParams {
  incomeReduction: number;
  rentEscalation: number;
  expenseInflation: number;
}

export const DEFAULT_CUSTOM_STRESS_PARAMS: CustomStressParams = {
  incomeReduction: 15,
  rentEscalation: 10,
  expenseInflation: 20,
};

export function hasValidPropertyRent(
  property: PropertyFinancialProfile | null | undefined
): boolean {
  return Boolean(property && isPositiveFinite(property.monthlyRent));
}

export function hasValidUserIncome(
  userProfile: UserFinancialContext | null | undefined
): boolean {
  return Boolean(userProfile && isPositiveFinite(userProfile.monthlyIncome));
}

/**
 * AI Advisor & Stress Test readiness requires a selected property with finite
 * monthlyRent > 0 and a tenant profile with finite monthlyIncome > 0.
 */
export function isAdvisoryReady(
  property: PropertyFinancialProfile | null | undefined,
  userProfile: UserFinancialContext | null | undefined
): boolean {
  return hasValidPropertyRent(property) && hasValidUserIncome(userProfile);
}

export type AdvisoryValidationResult =
  | { valid: true }
  | {
      valid: false;
      reason: 'missing-property' | 'invalid-rent' | 'missing-income' | 'invalid-optional';
      message: string;
    };

/**
 * Validates all required and optional numeric inputs before dispatching any
 * AI Advisor diagnosis, stress-test, or Q&A request.
 */
export function validateAdvisoryInputs(
  property: PropertyFinancialProfile | null | undefined,
  userProfile: UserFinancialContext | null | undefined
): AdvisoryValidationResult {
  if (!property) {
    return {
      valid: false,
      reason: 'missing-property',
      message: 'Please select or configure a rental property to evaluate.',
    };
  }

  if (!isPositiveFinite(property.monthlyRent)) {
    return {
      valid: false,
      reason: 'invalid-rent',
      message:
        'Selected property must have a finite monthly rent greater than ₹0 before running AI advice or stress tests.',
    };
  }

  const invalidPropertyOptional = findInvalidOptionalPropertyField(property);
  if (invalidPropertyOptional) {
    return {
      valid: false,
      reason: 'invalid-optional',
      message: invalidPropertyOptional,
    };
  }

  if (!userProfile || !isPositiveFinite(userProfile.monthlyIncome)) {
    return {
      valid: false,
      reason: 'missing-income',
      message:
        'Please configure a valid net monthly take-home income greater than ₹0 in the Tenant Budget Profile.',
    };
  }

  const invalidUserOptional = findInvalidOptionalUserField(userProfile);
  if (invalidUserOptional) {
    return {
      valid: false,
      reason: 'invalid-optional',
      message: invalidUserOptional,
    };
  }

  if (
    userProfile.customHousingRatioPercentage !== undefined &&
    userProfile.customHousingRatioPercentage !== null
  ) {
    const ratio = userProfile.customHousingRatioPercentage;
    if (typeof ratio !== 'number' || !Number.isFinite(ratio) || ratio < 10 || ratio > 60) {
      return {
        valid: false,
        reason: 'invalid-optional',
        message: 'Custom housing ratio must be a valid number between 10% and 60%.',
      };
    }
  }

  return { valid: true };
}

function normalizeNumericField(value: number | null | undefined): number | null | 'invalid' {
  if (value === undefined || value === null) {
    return null;
  }
  if (typeof value !== 'number' || !Number.isFinite(value)) {
    return 'invalid';
  }
  return value === 0 ? 0 : value;
}

/**
 * Produces a deterministic canonical fingerprint for material property and user
 * financial inputs, including customHousingRatioPercentage and all secondary
 * property fees/expenses, while ignoring key ordering and presentation-only state.
 */
export function buildAdvisorContextFingerprint(
  property: PropertyFinancialProfile | null | undefined,
  userProfile: UserFinancialContext | null | undefined
): string {
  const canonicalProperty = property
    ? [
        property.propertyId ?? null,
        property.locality ?? null,
        normalizeNumericField(property.monthlyRent),
        normalizeNumericField(property.maintenanceCharges),
        normalizeNumericField(property.utilityExpenses),
        normalizeNumericField(property.commuteExpenses),
        normalizeNumericField(property.otherHousingExpenses),
        normalizeNumericField(property.securityDeposit),
        normalizeNumericField(property.brokerageFee),
        normalizeNumericField(property.movingAndSetupCosts),
      ]
    : null;

  const canonicalUser = userProfile
    ? [
        normalizeNumericField(userProfile.monthlyIncome),
        normalizeNumericField(userProfile.nonHousingLivingExpenses),
        normalizeNumericField(userProfile.monthlySavingsTarget),
        normalizeNumericField(userProfile.currentSavings),
        normalizeNumericField(userProfile.customHousingRatioPercentage),
      ]
    : null;

  return JSON.stringify([canonicalProperty, canonicalUser]);
}
