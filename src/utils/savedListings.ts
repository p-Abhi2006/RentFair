import type { RentalListing } from '../types/rental';

export const SAVED_LISTINGS_STORAGE_KEY = 'rentfair_saved_listings';

/**
 * Validates that a parsed storage entry is a non-array object with a non-empty string ID.
 */
export function isValidSavedListing(value: unknown): value is RentalListing {
  if (value === null || typeof value !== 'object' || Array.isArray(value)) {
    return false;
  }
  const candidate = value as Record<string, unknown>;
  return typeof candidate.id === 'string' && candidate.id.trim().length > 0;
}

/**
 * Safely parses serialized saved listings from localStorage, returning an empty array
 * for missing keys, malformed JSON, non-array values, or invalid entries while
 * preserving valid unique listing records.
 */
export function parseSavedListings(raw: string | null | undefined): RentalListing[] {
  if (typeof raw !== 'string' || raw.trim().length === 0) {
    return [];
  }
  try {
    const parsed: unknown = JSON.parse(raw);
    if (!Array.isArray(parsed)) {
      return [];
    }
    const seenIds = new Set<string>();
    const validListings: RentalListing[] = [];
    for (const item of parsed) {
      if (isValidSavedListing(item) && !seenIds.has(item.id)) {
        seenIds.add(item.id);
        validListings.push(item);
      }
    }
    return validListings;
  } catch {
    return [];
  }
}

/**
 * Loads and validates saved listings from a Web Storage-compatible object without throwing.
 */
export function loadSavedListingsFromStorage(
  storage: Pick<Storage, 'getItem'> | null | undefined,
  storageKey: string = SAVED_LISTINGS_STORAGE_KEY
): RentalListing[] {
  try {
    const raw = storage?.getItem(storageKey);
    return parseSavedListings(raw);
  } catch {
    return [];
  }
}
