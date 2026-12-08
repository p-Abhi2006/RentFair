import type { MarketBaseline } from '../types/rental.ts';

export type OverviewViewState = 'loading' | 'error' | 'welcome' | 'results';

export interface OverviewViewStateInput {
  isSearching: boolean;
  searchError?: string | null;
  isDemoMode?: boolean;
  listingsCount: number;
  baselineLocality?: string | null;
}

/**
 * Resolves the mutually exclusive primary Overview body state so loading
 * never exposes stale or zero-placeholder baseline cards underneath the spinner.
 */
export function resolveOverviewViewState(
  input: OverviewViewStateInput
): OverviewViewState {
  if (input.isSearching) {
    return 'loading';
  }
  if (input.searchError && !input.isDemoMode) {
    return 'error';
  }
  if (!input.isDemoMode && input.listingsCount === 0 && !input.baselineLocality?.trim()) {
    return 'welcome';
  }
  return 'results';
}

/**
 * Resolves the active locality label displayed in the loading pipeline banner.
 */
export function resolveLoadingLocality(
  currentParamsLocation?: string | null,
  baselineLocality?: string | null
): string {
  const paramLoc = currentParamsLocation?.trim();
  if (paramLoc) {
    return paramLoc;
  }
  const baseLoc = baselineLocality?.trim();
  if (baseLoc) {
    return baseLoc;
  }
  return 'Target Locality';
}

/**
 * Distinguishes a populated backend/demo baseline from an empty placeholder baseline.
 */
export function hasPopulatedBaseline(baseline: MarketBaseline | null | undefined): boolean {
  if (!baseline || !baseline.locality?.trim()) {
    return false;
  }
  return Boolean(
    baseline.generatedAt ||
      baseline.medianRent !== null ||
      baseline.sampleSize > 0
  );
}
