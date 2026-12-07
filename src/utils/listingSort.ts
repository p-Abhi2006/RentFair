import type { RentalListing, SearchFilterParams } from '../types/rental';

function finiteOrFallback(value: number | null | undefined, fallback: number): number {
  return value != null && typeof value === 'number' && Number.isFinite(value) ? value : fallback;
}

/**
 * Sorts rental listings locally using the exact same comparison semantics
 * as backend RentalSearchService.getComparator so Demo Mode sorting matches live searches.
 */
export function sortRentalListings(
  listings: readonly RentalListing[],
  sortBy: SearchFilterParams['sortBy'] | string | null | undefined
): RentalListing[] {
  const normalizedSort = typeof sortBy === 'string' ? sortBy.trim().toLowerCase() : 'fairness';
  const copy = [...listings];

  switch (normalizedSort) {
    case 'price_low':
      return copy.sort(
        (a, b) =>
          finiteOrFallback(a.rentAmount, Number.POSITIVE_INFINITY) -
          finiteOrFallback(b.rentAmount, Number.POSITIVE_INFINITY)
      );

    case 'price_high':
      return copy.sort(
        (a, b) => finiteOrFallback(b.rentAmount, 0) - finiteOrFallback(a.rentAmount, 0)
      );

    case 'area_desc':
      return copy.sort(
        (a, b) =>
          finiteOrFallback(b.carpetAreaSqft, 0) - finiteOrFallback(a.carpetAreaSqft, 0)
      );

    case 'variance_asc':
      return copy.sort(
        (a, b) =>
          finiteOrFallback(a.variancePercentage, Number.POSITIVE_INFINITY) -
          finiteOrFallback(b.variancePercentage, Number.POSITIVE_INFINITY)
      );

    case 'fairness':
    default:
      // Highest fairness score first; unassessed (null) always sorts after genuine 0-score listings
      return copy.sort(
        (a, b) => finiteOrFallback(b.fairnessScore, -1) - finiteOrFallback(a.fairnessScore, -1)
      );
  }
}
