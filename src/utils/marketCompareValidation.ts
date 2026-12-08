import type { LocationComparisonRequest } from '../types/rental.ts';

export const MIN_COMPARE_LOCATIONS = 2;
export const MAX_COMPARE_LOCATIONS = 5;
export const MAX_LOCATION_LENGTH = 100;
export const MAX_BHK_COUNT = 20;
export const MAX_AREA_SQFT = 1_000_000;

const CONTROL_CHAR_REGEX = /[\u0000-\u001F\u007F]/;
const ALPHANUMERIC_REGEX = /[\p{L}\p{N}]/u;
const WHOLE_NUMBER_REGEX = /^-?\d+$/;

export type LocationValidationResult =
  | { valid: true; normalized: string }
  | { valid: false; message: string };

/**
 * Validates a single locality input against backend SearchInputValidator rules:
 * non-blank, no control characters, max 100 chars, contains alphanumeric text.
 */
export function validateComparisonLocation(raw: string): LocationValidationResult {
  const trimmed = raw.trim();
  if (!trimmed) {
    return { valid: false, message: 'Please enter a locality name.' };
  }
  if (CONTROL_CHAR_REGEX.test(trimmed)) {
    return { valid: false, message: 'Locality name contains invalid control characters.' };
  }
  if (trimmed.length > MAX_LOCATION_LENGTH) {
    return {
      valid: false,
      message: `Locality name must not exceed ${MAX_LOCATION_LENGTH} characters.`,
    };
  }
  if (!ALPHANUMERIC_REGEX.test(trimmed)) {
    return {
      valid: false,
      message: 'Locality name must contain at least one letter or number.',
    };
  }
  return { valid: true, normalized: trimmed };
}

export type AreaParseResult =
  | { valid: true; value: number | undefined }
  | { valid: false; message: string };

/**
 * Parses optional integer sq.ft bounds matching LocationComparisonRequest DTO:
 * omitted/blank -> undefined, valid non-negative integer <= 1,000,000 (including 0),
 * rejects negative, decimal, non-finite, or oversized values.
 */
export function parseOptionalAreaField(
  raw: string,
  fieldLabel: 'Minimum area' | 'Maximum area'
): AreaParseResult {
  const trimmed = raw.trim();
  if (trimmed === '') {
    return { valid: true, value: undefined };
  }

  if (!WHOLE_NUMBER_REGEX.test(trimmed)) {
    return {
      valid: false,
      message: `${fieldLabel} must be a whole number between 0 and ${MAX_AREA_SQFT.toLocaleString('en-IN')} sq.ft.`,
    };
  }

  const parsed = Number(trimmed);
  if (!Number.isSafeInteger(parsed)) {
    return {
      valid: false,
      message: `${fieldLabel} must be a valid finite integer.`,
    };
  }
  if (parsed < 0) {
    return {
      valid: false,
      message: `${fieldLabel} cannot be negative.`,
    };
  }
  if (parsed > MAX_AREA_SQFT) {
    return {
      valid: false,
      message: `${fieldLabel} must not exceed ${MAX_AREA_SQFT.toLocaleString('en-IN')} sq.ft.`,
    };
  }

  return { valid: true, value: parsed };
}

export interface MarketCompareFormInputs {
  selectedLocations: string[];
  bhk: string;
  propertyType: string;
  furnishing: string;
  minArea: string;
  maxArea: string;
}

export type MarketCompareValidationResult =
  | { valid: true; request: LocationComparisonRequest }
  | {
      valid: false;
      field: 'locations' | 'bhk' | 'minArea' | 'maxArea';
      message: string;
    };

/**
 * Validates all Market Compare form fields prior to dispatching an API request
 * and builds the normalized LocationComparisonRequest payload.
 */
export function validateMarketCompareSubmission(
  inputs: MarketCompareFormInputs
): MarketCompareValidationResult {
  const cleanedLocations: string[] = [];
  const seen = new Set<string>();

  for (const rawLoc of inputs.selectedLocations) {
    const locCheck = validateComparisonLocation(rawLoc);
    if (!locCheck.valid) {
      return {
        valid: false,
        field: 'locations',
        message: locCheck.message,
      };
    }
    const key = locCheck.normalized.toLowerCase();
    if (!seen.has(key)) {
      seen.add(key);
      cleanedLocations.push(locCheck.normalized);
    }
  }

  if (cleanedLocations.length < MIN_COMPARE_LOCATIONS) {
    return {
      valid: false,
      field: 'locations',
      message: `Please select at least ${MIN_COMPARE_LOCATIONS} distinct locations (maximum ${MAX_COMPARE_LOCATIONS}) to compare rental markets.`,
    };
  }

  if (cleanedLocations.length > MAX_COMPARE_LOCATIONS) {
    return {
      valid: false,
      field: 'locations',
      message: `Please select a maximum of ${MAX_COMPARE_LOCATIONS} locations for comparison.`,
    };
  }

  let parsedBhk: number | null = null;
  if (inputs.bhk !== 'all') {
    const bhkTrimmed = inputs.bhk.trim();
    if (!WHOLE_NUMBER_REGEX.test(bhkTrimmed)) {
      return {
        valid: false,
        field: 'bhk',
        message: 'BHK configuration must be a valid integer or All BHKs.',
      };
    }
    const bhkNum = Number(bhkTrimmed);
    if (!Number.isSafeInteger(bhkNum) || bhkNum < 0 || bhkNum > MAX_BHK_COUNT) {
      return {
        valid: false,
        field: 'bhk',
        message: `BHK must be between 0 and ${MAX_BHK_COUNT}.`,
      };
    }
    parsedBhk = bhkNum;
  }

  const minCheck = parseOptionalAreaField(inputs.minArea, 'Minimum area');
  if (!minCheck.valid) {
    return {
      valid: false,
      field: 'minArea',
      message: minCheck.message,
    };
  }

  const maxCheck = parseOptionalAreaField(inputs.maxArea, 'Maximum area');
  if (!maxCheck.valid) {
    return {
      valid: false,
      field: 'maxArea',
      message: maxCheck.message,
    };
  }

  if (
    minCheck.value !== undefined &&
    maxCheck.value !== undefined &&
    minCheck.value > maxCheck.value
  ) {
    return {
      valid: false,
      field: 'minArea',
      message: 'Minimum area cannot be greater than maximum area.',
    };
  }

  return {
    valid: true,
    request: {
      locations: cleanedLocations,
      bhk: parsedBhk,
      propertyType: inputs.propertyType !== 'all' ? inputs.propertyType : undefined,
      furnishing: inputs.furnishing !== 'all' ? inputs.furnishing : undefined,
      minArea: minCheck.value,
      maxArea: maxCheck.value,
    },
  };
}
