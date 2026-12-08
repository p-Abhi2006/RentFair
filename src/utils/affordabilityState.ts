import type {
  PropertyFinancialProfile,
  UserFinancialContext,
} from '../types/finance.ts';

export function isPositiveFinite(value: number | null | undefined): boolean {
  return typeof value === 'number' && Number.isFinite(value) && value > 0;
}

/**
 * Validates optional non-negative financial fields:
 * permits `undefined` or `null` (omitted) and finite numbers `>= 0`;
 * rejects negative numbers, `NaN`, `Infinity`, and `-Infinity`.
 */
export function isOptionalNonNegativeFinite(value: number | null | undefined): boolean {
  if (value === undefined || value === null) {
    return true;
  }
  return typeof value === 'number' && Number.isFinite(value) && value >= 0;
}

const OPTIONAL_USER_FIELDS: ReadonlyArray<{
  key: keyof UserFinancialContext;
  label: string;
}> = [
  { key: 'nonHousingLivingExpenses', label: 'Living expenses' },
  { key: 'currentSavings', label: 'Liquid savings' },
  { key: 'monthlySavingsTarget', label: 'Monthly savings goal' },
];

const OPTIONAL_PROPERTY_FIELDS: ReadonlyArray<{
  key: keyof PropertyFinancialProfile;
  label: string;
}> = [
  { key: 'maintenanceCharges', label: 'Maintenance charges' },
  { key: 'utilityExpenses', label: 'Utility expenses' },
  { key: 'commuteExpenses', label: 'Commute expenses' },
  { key: 'otherHousingExpenses', label: 'Other housing expenses' },
  { key: 'securityDeposit', label: 'Security deposit' },
  { key: 'brokerageFee', label: 'Brokerage fee' },
  { key: 'movingAndSetupCosts', label: 'Moving & setup costs' },
];

/**
 * Validates optional non-negative numeric fields on `UserFinancialContext`.
 * Returns a descriptive validation error message or `null` when valid.
 */
export function findInvalidOptionalUserField(
  userProfile: UserFinancialContext
): string | null {
  for (const field of OPTIONAL_USER_FIELDS) {
    if (!isOptionalNonNegativeFinite(userProfile[field.key])) {
      return `${field.label} must be a valid non-negative number.`;
    }
  }
  return null;
}

/**
 * Validates optional non-negative numeric fields on `PropertyFinancialProfile`.
 * Returns a descriptive validation error message or `null` when valid.
 */
export function findInvalidOptionalPropertyField(
  property: PropertyFinancialProfile
): string | null {
  for (const field of OPTIONAL_PROPERTY_FIELDS) {
    const val = property[field.key] as number | null | undefined;
    if (!isOptionalNonNegativeFinite(val)) {
      return `${field.label} must be a valid non-negative number.`;
    }
  }
  return null;
}

export type SingleValidationResult =
  | { valid: true }
  | {
      valid: false;
      reason: 'missing-income' | 'missing-rent' | 'invalid-optional';
      message: string;
    };

/**
 * Validates required income/rent and optional non-negative numeric fields before
 * dispatching a single-property affordability evaluation.
 */
export function validateSingleAffordabilityInputs(
  property: PropertyFinancialProfile,
  userProfile: UserFinancialContext
): SingleValidationResult {
  if (!isPositiveFinite(userProfile.monthlyIncome)) {
    return {
      valid: false,
      reason: 'missing-income',
      message:
        'Please specify your net monthly take-home income in the financial profile to evaluate affordability.',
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

  if (!isPositiveFinite(property.monthlyRent)) {
    return {
      valid: false,
      reason: 'missing-rent',
      message: 'Please specify a monthly rent greater than zero.',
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

  return { valid: true };
}

export type ComparisonValidationResult =
  | { valid: true }
  | {
      valid: false;
      reason: 'empty-properties' | 'missing-income' | 'missing-rent' | 'invalid-optional';
      message: string;
    };

/**
 * Validates comparison properties, tenant income, and optional numeric fields
 * before executing multi-property comparison.
 */
export function validateComparisonInputs(
  properties: PropertyFinancialProfile[],
  userProfile: UserFinancialContext
): ComparisonValidationResult {
  if (properties.length === 0) {
    return {
      valid: false,
      reason: 'empty-properties',
      message: 'At least one property must be configured for comparison.',
    };
  }

  if (!isPositiveFinite(userProfile.monthlyIncome)) {
    return {
      valid: false,
      reason: 'missing-income',
      message:
        'Please specify your net monthly take-home income in the financial profile to run comparison.',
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

  if (properties.some((p) => !isPositiveFinite(p.monthlyRent))) {
    return {
      valid: false,
      reason: 'missing-rent',
      message: 'All comparison properties must have a monthly rent greater than zero.',
    };
  }

  for (const prop of properties) {
    const invalidPropOptional = findInvalidOptionalPropertyField(prop);
    if (invalidPropOptional) {
      return {
        valid: false,
        reason: 'invalid-optional',
        message: invalidPropOptional,
      };
    }
  }

  return { valid: true };
}

export function shouldScheduleSingleDebounce(params: {
  activeMode: 'single' | 'compare';
  hasSingleEvaluation: boolean;
  propertyRent: number | null | undefined;
  userProfile: UserFinancialContext;
}): boolean {
  return (
    params.activeMode === 'single' &&
    params.hasSingleEvaluation &&
    isPositiveFinite(params.propertyRent) &&
    isPositiveFinite(params.userProfile.monthlyIncome) &&
    findInvalidOptionalUserField(params.userProfile) === null
  );
}
