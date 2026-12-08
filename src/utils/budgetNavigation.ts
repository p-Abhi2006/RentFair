import type { RentalListing, SearchFilterParams } from '../types/rental.ts';
import { isValidRent } from './formatters.ts';
import { sortRentalListings } from './listingSort.ts';

export interface BudgetSearchPlanInput {
  maxRent: number;
  isDemoMode: boolean;
  searchParams: SearchFilterParams;
  demoListings: RentalListing[];
}

export type BudgetSearchPlan =
  | {
      mode: 'demo';
      updatedParams: SearchFilterParams;
      filteredListings: RentalListing[];
      toast: { type: 'success' | 'info'; message: string };
    }
  | {
      mode: 'empty-location';
      updatedParams: SearchFilterParams;
      toast: { type: 'info'; message: string };
    }
  | {
      mode: 'live';
      updatedParams: SearchFilterParams;
      successMessage: string;
    };

/**
 * Resolves Budget-to-Search navigation explicitly across Demo Mode, empty
 * locality, and active Live Search without dispatching guaranteed-invalid
 * requests or mixing mock and live datasets.
 */
export function resolveBudgetToSearchPlan({
  maxRent,
  isDemoMode,
  searchParams,
  demoListings,
}: BudgetSearchPlanInput): BudgetSearchPlan {
  const normalizedMaxRent = Math.max(1, Math.round(maxRent));
  const updatedParams: SearchFilterParams = {
    ...searchParams,
    maxRent: normalizedMaxRent,
  };
  const formattedMaxRent = `₹${normalizedMaxRent.toLocaleString('en-IN')}/mo`;

  if (isDemoMode) {
    const matchingDemo = demoListings.filter(
      (item) =>
        item.rentAmount != null &&
        isValidRent(item.rentAmount) &&
        item.rentAmount <= normalizedMaxRent
    );
    const filteredListings = sortRentalListings(matchingDemo, updatedParams.sortBy);

    if (filteredListings.length === 0) {
      return {
        mode: 'demo',
        updatedParams,
        filteredListings,
        toast: {
          type: 'info',
          message: `Budget cap set to ${formattedMaxRent}. No Demo Mode properties match this cap.`,
        },
      };
    }

    return {
      mode: 'demo',
      updatedParams,
      filteredListings,
      toast: {
        type: 'success',
        message: `Applied ${formattedMaxRent} budget cap in Demo Mode (${filteredListings.length} matching properties)`,
      },
    };
  }

  if (!updatedParams.location.trim()) {
    return {
      mode: 'empty-location',
      updatedParams,
      toast: {
        type: 'info',
        message: `Budget cap set to ${formattedMaxRent}. Enter a locality to search rentals.`,
      },
    };
  }

  return {
    mode: 'live',
    updatedParams,
    successMessage: `Rental search filtered to maximum budget of ${formattedMaxRent}`,
  };
}
