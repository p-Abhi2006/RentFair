import type { FairnessCategory } from '../types/rental';

/**
 * Validates whether a rent amount is a valid positive number.
 * Disqualifies null, undefined, non-numbers, NaN, infinite, zero, negative, and near-zero amounts (< 1).
 */
export function isValidRent(amount: number | null | undefined): boolean {
  if (amount == null) return false;
  const num = typeof amount === 'number' ? amount : Number(amount);
  if (isNaN(num) || !isFinite(num)) return false;
  return num >= 1;
}

export function formatCurrency(amount: number | null | undefined): string {
  if (!isValidRent(amount)) {
    return 'Price on request';
  }
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(amount as number);
}

/**
 * Standard Indian Rupee currency formatter for financial planning.
 * Handles zero and negative values cleanly.
 * If fallbackOnUnavailable is provided, null/undefined amounts return the fallback string
 * instead of silently coercing to '₹0'.
 */
export function formatInr(amount: number | null | undefined, fallbackOnUnavailable?: string): string {
  if (amount == null || isNaN(amount)) {
    return fallbackOnUnavailable !== undefined ? fallbackOnUnavailable : '₹0';
  }
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(amount);
}

/**
 * Returns formatted INR string, or an explicit unavailable message when amount is null/undefined.
 */
export function formatInrOrUnavailable(amount: number | null | undefined, fallback: string = 'Not specified'): string {
  return formatInr(amount, fallback);
}

export function formatPricePerSqft(pricePerSqft: number | null | undefined): string {
  if (pricePerSqft == null || isNaN(pricePerSqft) || pricePerSqft < 1) {
    return '₹/sqft unavailable';
  }
  return `₹${Math.round(pricePerSqft)}/sqft`;
}

export function formatArea(sqft: number | null | undefined): string {
  if (sqft == null || isNaN(sqft) || sqft <= 0) {
    return 'Area not specified';
  }
  return `${sqft.toLocaleString('en-IN')} sq.ft`;
}

export function isValidFairnessScore(score: number | null | undefined): score is number {
  return score != null && typeof score === 'number' && !isNaN(score) && isFinite(score);
}

/**
 * Formats signed variance relative to the locality median without introducing
 * competing category classifications. Classification labels come exclusively
 * from the backend's authoritative `fairnessCategory`.
 */
export function formatVariance(
  variance: number | null | undefined
): { text: string; isPositive: boolean; isNeutral: boolean } {
  if (variance == null || isNaN(variance) || !isFinite(variance)) {
    return { text: 'Baseline Not Applicable', isPositive: false, isNeutral: true };
  }
  const rounded = Math.round(variance * 10) / 10;
  if (rounded === 0) {
    return { text: 'At locality median (0%)', isPositive: false, isNeutral: true };
  }
  if (rounded > 0) {
    return { text: `+${rounded}% vs median`, isPositive: false, isNeutral: false };
  }
  return { text: `${rounded}% vs median`, isPositive: true, isNeutral: false };
}

/**
 * Formats the rupee difference between target rent and locality median.
 * Returns null if either value is invalid.
 */
export function formatRupeeDifference(
  rentAmount: number | null | undefined,
  medianRent: number | null | undefined
): { amount: number; text: string; direction: 'higher' | 'lower' | 'equal' } | null {
  if (!isValidRent(rentAmount) || !isValidRent(medianRent)) {
    return null;
  }
  const diff = Math.round(rentAmount! - medianRent!);
  if (diff === 0) {
    return { amount: 0, text: 'At typical rent', direction: 'equal' };
  }
  if (diff > 0) {
    return { amount: diff, text: `₹${Math.abs(diff).toLocaleString('en-IN')}/mo above typical`, direction: 'higher' };
  }
  return { amount: Math.abs(diff), text: `₹${Math.abs(diff).toLocaleString('en-IN')}/mo below typical`, direction: 'lower' };
}

export interface FairnessColorDetails {
  badgeBg: string;
  badgeText: string;
  badgeBorder: string;
  dotColor: string;
  strokeColor: string;
  pinDotBg: string;
  cardHoverBorder: string;
  label: string;
  shortLabel: string;
  recommendation: string;
}

const UNASSESSED_FAIRNESS_DETAILS: FairnessColorDetails = {
  badgeBg: 'bg-slate-900/80',
  badgeText: 'text-slate-300',
  badgeBorder: 'border-slate-700/80',
  dotColor: 'bg-slate-500',
  strokeColor: '#64748b',
  pinDotBg: 'bg-slate-400 border-slate-200',
  cardHoverBorder: 'hover:border-slate-600/50',
  label: 'Unassessed',
  shortLabel: 'Unassessed',
  recommendation: 'Price is unlisted or insufficient similar rentals found to create a market benchmark.',
};

/**
 * Maps the backend's authoritative FairnessCategory to consistent UI labels,
 * badge styling, gauge stroke color, and market position pin color.
 *
 * IMPORTANT: Never infer above/below direction or override the category from
 * the fairness score — the score measures deviation magnitude, not direction.
 */
export function getFairnessColorDetails(
  category: FairnessCategory | null | undefined
): FairnessColorDetails {
  if (!category) {
    return UNASSESSED_FAIRNESS_DETAILS;
  }
  switch (category) {
    case 'SIGNIFICANTLY_BELOW_TYPICAL':
    case 'HIGHLY_COMPETITIVE':
      return {
        badgeBg: 'bg-emerald-950/80',
        badgeText: 'text-emerald-300',
        badgeBorder: 'border-emerald-700/80',
        dotColor: 'bg-emerald-400',
        strokeColor: '#10b981', // emerald-500
        pinDotBg: 'bg-emerald-400 border-emerald-200 shadow-[0_0_8px_rgba(52,211,153,0.6)]',
        cardHoverBorder: 'hover:border-emerald-500/60',
        label: 'Significantly Below Typical',
        shortLabel: 'Significantly Below Typical',
        recommendation: 'Substantial discount below neighborhood typical rent. Verify property condition and maintenance terms.',
      };
    case 'BELOW_TYPICAL':
      return {
        badgeBg: 'bg-teal-950/80',
        badgeText: 'text-teal-300',
        badgeBorder: 'border-teal-700/80',
        dotColor: 'bg-teal-400',
        strokeColor: '#14b8a6', // teal-500
        pinDotBg: 'bg-teal-400 border-teal-200 shadow-[0_0_8px_rgba(45,212,191,0.6)]',
        cardHoverBorder: 'hover:border-teal-500/60',
        label: 'Below Typical',
        shortLabel: 'Below Typical',
        recommendation: 'Competitive asking rent below neighborhood typical rate.',
      };
    case 'FAIR':
      return {
        badgeBg: 'bg-sky-950/80',
        badgeText: 'text-sky-300',
        badgeBorder: 'border-sky-700/80',
        dotColor: 'bg-sky-400',
        strokeColor: '#38bdf8', // sky-400
        pinDotBg: 'bg-sky-400 border-sky-200 shadow-[0_0_8px_rgba(56,189,248,0.6)]',
        cardHoverBorder: 'hover:border-sky-500/60',
        label: 'Near Typical',
        shortLabel: 'Near Typical',
        recommendation: 'Asking rent matches the typical neighborhood rate for similar properties.',
      };
    case 'ABOVE_TYPICAL':
    case 'SLIGHTLY_HIGH':
      return {
        badgeBg: 'bg-amber-950/80',
        badgeText: 'text-amber-300',
        badgeBorder: 'border-amber-700/80',
        dotColor: 'bg-amber-400',
        strokeColor: '#f59e0b', // amber-500
        pinDotBg: 'bg-amber-400 border-amber-200 shadow-[0_0_8px_rgba(251,191,36,0.6)]',
        cardHoverBorder: 'hover:border-amber-500/60',
        label: 'Above Typical',
        shortLabel: 'Above Typical',
        recommendation: 'Asking a modest premium over neighborhood typical rent. Check if amenities or furnishing justify the difference.',
      };
    case 'SIGNIFICANTLY_ABOVE_TYPICAL':
    case 'OVERPRICED':
    case 'EXTREME_OUTLIER':
      return {
        badgeBg: 'bg-rose-950/80',
        badgeText: 'text-rose-300',
        badgeBorder: 'border-rose-700/80',
        dotColor: 'bg-rose-400',
        strokeColor: '#f43f5e', // rose-500
        pinDotBg: 'bg-rose-400 border-rose-200 shadow-[0_0_8px_rgba(251,113,133,0.6)]',
        cardHoverBorder: 'hover:border-rose-500/60',
        label: 'Significantly Above Typical',
        shortLabel: 'Significantly Above Typical',
        recommendation: 'Substantial premium over neighborhood typical rent. High potential for negotiation unless exceptional amenities are included.',
      };
    default:
      return UNASSESSED_FAIRNESS_DETAILS;
  }
}
