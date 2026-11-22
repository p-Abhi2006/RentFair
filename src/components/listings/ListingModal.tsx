import React, { useEffect } from 'react';
import { RentalListing, MarketBaseline } from '../../types/rental';
import {
  formatCurrency,
  formatInr,
  formatPricePerSqft,
  formatArea,
  formatVariance,
  formatRupeeDifference,
  isValidRent,
  isValidFairnessScore,
  getFairnessColorDetails,
} from '../../utils/formatters';
import { FairnessScoreGauge } from '../common/FairnessScoreGauge';
import { MarketPositionScale } from '../common/MarketPositionScale';
import { FeedbackWidget } from '../common/FeedbackWidget';
import {
  X,
  MapPin,
  Info,
  Scale,
  Bookmark,
  ShieldCheck,
  TrendingDown,
  TrendingUp,
  AlertTriangle,
  ExternalLink,
  Home,
  Building,
  Check,
  Minus,
  Sparkles,
  Wallet,
} from 'lucide-react';

interface ListingModalProps {
  listing: RentalListing | null;
  baseline: MarketBaseline | null;
  onClose: () => void;
  onToggleCompare?: (listing: RentalListing) => void;
  isCompared?: boolean;
  onToggleSave?: (listing: RentalListing) => void;
  isSaved?: boolean;
  onTestAffordability?: (listing: RentalListing) => void;
  onOpenAdvisor?: (listing: RentalListing) => void;
}

export const ListingModal: React.FC<ListingModalProps> = ({
  listing,
  baseline,
  onClose,
  onToggleCompare,
  isCompared = false,
  onToggleSave,
  isSaved = false,
  onTestAffordability,
  onOpenAdvisor,
}) => {
  // Close on Escape key press
  useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        onClose();
      }
    };
    if (listing) {
      window.addEventListener('keydown', handleKeyDown);
      document.body.style.overflow = 'hidden';
    }
    return () => {
      window.removeEventListener('keydown', handleKeyDown);
      document.body.style.overflow = 'unset';
    };
  }, [listing, onClose]);

  const [imageError, setImageError] = React.useState(false);

  if (!listing) return null;

  const isRentAvailable = isValidRent(listing.rentAmount);
  const isAreaAvailable = listing.carpetAreaSqft != null && !isNaN(listing.carpetAreaSqft) && listing.carpetAreaSqft > 0;
  const comparableMedian = isValidRent(listing.comparableMedianRent) ? listing.comparableMedianRent : null;
  const localityMedian = baseline?.medianRent ?? null;
  const benchmarkMedian = comparableMedian ?? null;
  const medianPricePerSqft = baseline?.medianPricePerSqft ?? null;
  const priceDiff = (isRentAvailable && benchmarkMedian != null) ? listing.rentAmount! - benchmarkMedian : null;
  const isHigher = priceDiff != null && priceDiff > 0;
  const isLower = priceDiff != null && priceDiff < 0;
  const isAssessed = isValidFairnessScore(listing.fairnessScore) && listing.fairnessCategory != null;
  const isUnassessed = !isAssessed || !isRentAvailable;
  const catStyles = getFairnessColorDetails(isAssessed ? listing.fairnessCategory : null);
  const variance = formatVariance(listing.variancePercentage);
  const rupeeDiff = benchmarkMedian != null ? formatRupeeDifference(listing.rentAmount, benchmarkMedian) : null;

  // Base rent availability check (unconfirmed maintenance and utility fees are never fabricated)

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-4 bg-slate-950/85 backdrop-blur-sm animate-in fade-in duration-200"
      role="dialog"
      aria-modal="true"
      aria-labelledby="modal-listing-title"
    >
      {/* Backdrop click handler */}
      <div className="fixed inset-0" onClick={onClose} aria-hidden="true" />

      <div className="relative w-full max-w-3xl max-h-[92vh] overflow-y-auto rounded-2xl bg-rf-surface border border-rf-border shadow-2xl p-5 sm:p-7 lg:p-8 z-10 focus:outline-none">
        {/* Close Button */}
        <button
          type="button"
          onClick={onClose}
          aria-label="Close property analysis modal"
          className="absolute top-4 right-4 sm:top-5 sm:right-5 p-2 rounded-xl bg-rf-surface-elevated hover:bg-rf-surface text-rf-text-muted hover:text-rf-text-primary transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rf-teal z-20"
        >
          <X className="w-5 h-5" aria-hidden="true" />
        </button>

        {/* 1. TOP PROPERTY BANNER & HEADER */}
        <div className="relative h-44 -mx-5 sm:-mx-7 lg:-mx-8 -mt-5 sm:-mt-7 lg:-mt-8 mb-6 bg-slate-950 overflow-hidden border-b border-rf-border">
          {listing.imageUrl && !imageError ? (
            <img
              src={listing.imageUrl}
              alt={listing.title}
              onError={() => setImageError(true)}
              className="w-full h-full object-cover"
            />
          ) : (
            <div className="w-full h-full bg-gradient-to-r from-slate-950 via-rf-surface-elevated to-slate-950 flex items-center justify-center relative">
              <div className="absolute inset-0 opacity-20 bg-[linear-gradient(to_right,#38BDF8_1px,transparent_1px),linear-gradient(to_bottom,#38BDF8_1px,transparent_1px)] bg-[size:24px_24px]" />
              <div className="relative text-center">
                <Building className="w-10 h-10 text-slate-600/70 mx-auto mb-1" />
                <span className="text-xs font-mono text-slate-500">
                  {listing.propertyType ? listing.propertyType.replace(/_/g, ' ') : 'Property Valuation Dossier'}
                </span>
              </div>
            </div>
          )}
          <div className="absolute inset-0 bg-gradient-to-t from-rf-surface via-rf-surface/40 to-transparent" />

          {/* Locality badge & Elevated Source Link on image */}
          <div className="absolute bottom-3 left-5 sm:left-7 lg:left-8 right-5 sm:right-7 lg:right-8 flex items-center justify-between gap-2">
            <div className="flex items-center gap-2 truncate">
              <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-lg bg-black/70 backdrop-blur-md border border-white/10 text-xs font-semibold text-white">
                <MapPin className="w-3.5 h-3.5 text-rf-teal" />
                <span>
                  {listing.locality}
                  {listing.city && listing.city.trim().toLowerCase() !== listing.locality.trim().toLowerCase()
                    ? `, ${listing.city}`
                    : ''}
                </span>
                {listing.subLocality && <span className="text-slate-400">· {listing.subLocality}</span>}
              </span>
              {listing.sourcePlatform && (
                <span className="px-2 py-1 rounded-lg bg-black/70 backdrop-blur-md border border-white/10 text-[10px] font-mono uppercase text-slate-300">
                  {listing.sourcePlatform}
                </span>
              )}
            </div>

            {listing.isPlaceholder ? (
              <span className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-amber-950/80 border border-amber-600/70 text-amber-200 text-xs font-semibold shadow-md shrink-0">
                <Sparkles className="w-3.5 h-3.5 text-amber-400" aria-hidden="true" />
                <span>Sample Demo Listing</span>
              </span>
            ) : listing.sourceUrl ? (
              <a
                href={listing.sourceUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-teal-400 hover:bg-teal-300 text-slate-950 text-xs font-bold shadow-md transition-all shrink-0 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-teal-400"
                title={`Visit original listing on ${listing.sourcePlatform || 'source portal'} (opens in new tab)`}
              >
                <span>Visit Original Listing</span>
                <ExternalLink className="w-3.5 h-3.5" aria-hidden="true" />
              </a>
            ) : (
              <span className="px-2.5 py-1 rounded-lg bg-black/70 backdrop-blur-md border border-white/10 text-[11px] text-slate-400 font-medium shrink-0">
                Original link unavailable
              </span>
            )}
          </div>
        </div>

        {/* Title */}
        <div className="pr-10">
          <h2 id="modal-listing-title" className="text-xl sm:text-2xl font-bold text-rf-text-primary leading-snug">
            {listing.title}
          </h2>
        </div>

        {/* Demo Dataset Callout if sample data */}
        {listing.isPlaceholder && (
          <div className="mt-3 px-3.5 py-2.5 rounded-xl bg-amber-950/40 border border-amber-700/60 text-xs text-amber-200 flex items-start sm:items-center gap-2">
            <Sparkles className="w-4 h-4 text-amber-400 shrink-0 mt-0.5 sm:mt-0" aria-hidden="true" />
            <div>
              <strong>Illustrative Sample Listing:</strong> Part of RentFair's curated Bangalore demonstration dataset for exploratory evaluation.
            </div>
          </div>
        )}

        {/* LAYER 1: QUICK UNDERSTANDING (Advertised Rent, Market Alignment & Category) */}
        <div className="mt-6 p-5 sm:p-6 rounded-2xl bg-rf-bg-primary/90 border border-rf-border flex flex-col sm:flex-row sm:items-center justify-between gap-6 font-sans">
          <div className="flex-1">
            <div className="flex items-center gap-2 mb-1">
              <span className="text-xs font-semibold text-slate-400 uppercase tracking-wider block">
                Advertised Monthly Rent
              </span>
              {isRentAvailable && (
                <span className="text-[10px] px-2 py-0.5 rounded-full bg-emerald-950/60 border border-emerald-800 text-emerald-300 font-medium">
                  Verified from Source
                </span>
              )}
            </div>

            <div className="flex items-baseline gap-2">
              <span className="text-3xl sm:text-4xl font-bold font-sans text-white tracking-tight tabular-nums">
                {formatCurrency(listing.rentAmount)}
              </span>
              {isRentAvailable && (
                <span className="text-sm text-slate-400 font-sans">/month</span>
              )}
            </div>

            {/* Subtitle with source and comparable median benchmark comparison */}
            <p className="mt-1 text-xs text-slate-400">
              Listed base rent on <strong className="text-slate-200">{listing.sourcePlatform || 'portal'}</strong>
              {benchmarkMedian != null ? (
                <> · Comparable Median: <strong className="text-slate-200">{formatCurrency(benchmarkMedian)}/mo</strong></>
              ) : localityMedian != null ? (
                <> · Locality Median: <strong className="text-slate-200">{formatCurrency(localityMedian)}/mo</strong> <span className="text-[10px] text-slate-500">(general locality benchmark)</span></>
              ) : null}
            </p>

            {/* Rupee & Percentage Difference Badge */}
            {rupeeDiff && (
              <div className="mt-3 flex items-center gap-2">
                <span className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl text-xs font-semibold ${catStyles.badgeBg} ${catStyles.badgeText} ${catStyles.badgeBorder} border tabular-nums`}>
                  {priceDiff != null && priceDiff > 0 ? (
                    <TrendingUp className="w-3.5 h-3.5" aria-hidden="true" />
                  ) : priceDiff != null && priceDiff < 0 ? (
                    <TrendingDown className="w-3.5 h-3.5" aria-hidden="true" />
                  ) : (
                    <Minus className="w-3.5 h-3.5" aria-hidden="true" />
                  )}
                  <span>{rupeeDiff.text}</span>
                  {listing.variancePercentage != null && (
                    <span className="font-normal opacity-90">({variance.text})</span>
                  )}
                </span>
              </div>
            )}

            {(isRentAvailable || listing.depositAmount != null) && (
              <div className="mt-3 flex flex-wrap items-center gap-3 text-xs text-slate-400 font-sans">
                {isRentAvailable && (
                  <span className="text-slate-200 font-semibold">
                    {isAreaAvailable ? formatPricePerSqft(listing.pricePerSqft) : '₹/sqft unavailable'}
                  </span>
                )}
                {listing.depositAmount != null && (
                  <>
                    {isRentAvailable && <span className="text-slate-600" aria-hidden="true">•</span>}
                    <span>Security Deposit: {formatCurrency(listing.depositAmount)}</span>
                  </>
                )}
                {isAreaAvailable && (
                  <>
                    <span className="text-slate-600" aria-hidden="true">•</span>
                    <span>Carpet: {formatArea(listing.carpetAreaSqft)}</span>
                  </>
                )}
              </div>
            )}

            {/* Outlier Alert if flagged */}
            {listing.isStatisticalOutlier && (
              <div className="mt-3 inline-flex items-center gap-2 px-3 py-1.5 rounded-lg bg-amber-950/70 border border-amber-800 text-xs text-amber-300 font-medium">
                <AlertTriangle className="w-4 h-4 text-amber-400 shrink-0" aria-hidden="true" />
                <span>Significant Price Departure (Substantially outside typical neighborhood rent range)</span>
              </div>
            )}
          </div>

          {/* Focal Market Price Alignment Gauge */}
          <div className={`flex flex-col items-center justify-center p-4 rounded-xl ${isAssessed ? `${catStyles.badgeBg} ${catStyles.badgeBorder}` : 'bg-rf-surface border-rf-border'} border sm:self-center shrink-0 text-center max-w-[210px] transition-colors`}>
            <span className="text-[11px] font-semibold text-slate-300 uppercase tracking-wider mb-2">
              Market Price Alignment
            </span>
            <FairnessScoreGauge
              score={listing.fairnessScore}
              category={listing.fairnessCategory}
              variancePercentage={listing.variancePercentage}
              size="lg"
              showLabel={true}
              showVariance={false}
            />
            <p className="mt-2 text-[10px] text-slate-400 leading-tight text-center">
              Shows how closely this property's rent matches the typical rent of comparable properties. It does not measure property quality or listing authenticity.
            </p>
          </div>
        </div>

        {/* MARKET POSITION SCALE VISUALIZATION */}
        <div className="mt-6">
          <MarketPositionScale
            variancePercentage={listing.variancePercentage}
            category={isAssessed ? listing.fairnessCategory : null}
            q1={baseline?.rentIqr?.q1}
            median={benchmarkMedian ?? localityMedian}
            q3={baseline?.rentIqr?.q3}
            targetRent={listing.rentAmount}
            compact={false}
          />
        </div>

        {/* ADVERTISED RENT VS ESTIMATED MONTHLY OUTFLOW */}
        <div className="mt-6 p-5 rounded-2xl bg-rf-bg-primary/90 border border-rf-border font-sans">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2 border-b border-rf-border pb-3 mb-4">
            <div>
              <h3 className="text-xs font-semibold text-slate-200 uppercase tracking-wider flex items-center gap-1.5">
                <Wallet className="w-4 h-4 text-teal-400" aria-hidden="true" />
                <span>Advertised Rent vs. Estimated Monthly Outflow</span>
              </h3>
              <p className="text-xs text-slate-400 mt-0.5">
                Distinguishes the advertised base rent from your realistic monthly living commitment.
              </p>
            </div>
            <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-slate-900 border border-slate-700 text-teal-300 self-start sm:self-auto font-semibold">
              Cost Transparency
            </span>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            {/* Left: Advertised Base Commitment */}
            <div className="p-4 rounded-xl bg-rf-surface border border-rf-border flex flex-col justify-between">
              <div>
                <span className="text-[11px] font-semibold text-slate-400 uppercase tracking-wider block">
                  Advertised Base Rent
                </span>
                <div className="mt-1 flex items-baseline gap-1.5">
                  <span className="text-2xl font-bold text-white tabular-nums">
                    {formatCurrency(listing.rentAmount)}
                  </span>
                  {isRentAvailable && <span className="text-xs text-slate-400">/month</span>}
                </div>
                <p className="text-xs text-slate-400 mt-2 leading-relaxed">
                  Extracted directly from the {listing.sourcePlatform || 'portal'} listing. Excludes society maintenance and personal utility bills.
                </p>
              </div>

              <div className="mt-4 pt-3 border-t border-slate-800 text-xs text-slate-300 flex items-center justify-between">
                <span>Security Deposit:</span>
                <span className="font-semibold text-white">
                  {listing.depositAmount != null ? formatCurrency(listing.depositAmount) : 'Not disclosed in listing'}
                </span>
              </div>
            </div>

            {/* Right: Estimated Monthly Living Outflow */}
            <div className="p-4 rounded-xl bg-slate-900/60 border border-rf-border flex flex-col justify-between">
              <div>
                <div className="flex items-center justify-between">
                  <span className="text-[11px] font-semibold text-slate-300 uppercase tracking-wider block">
                    Estimated Total Monthly Outflow
                  </span>
                  <span className="text-[10px] px-2 py-0.5 rounded bg-amber-950/60 text-amber-300 border border-amber-800/60 font-mono font-medium">
                    Unconfirmed in Source
                  </span>
                </div>
                <div className="mt-2">
                  <span className="text-sm sm:text-base font-semibold text-amber-300/90 leading-snug block">
                    Additional monthly costs not fully available
                  </span>
                  <p className="text-xs text-slate-400 mt-1">
                    Source listing provides base rent only. Maintenance and utility charges are not itemized.
                  </p>
                </div>
                <div className="mt-3 space-y-1.5 text-xs text-slate-300 pt-3 border-t border-slate-800/80">
                  <div className="flex items-center justify-between">
                    <span className="text-slate-400">Advertised Base Rent:</span>
                    <span className="font-semibold text-white">{formatCurrency(listing.rentAmount)}</span>
                  </div>
                  <div className="flex items-center justify-between">
                    <span className="text-slate-400">Society Maintenance:</span>
                    <span className="text-slate-400 italic">Not disclosed in source listing</span>
                  </div>
                  <div className="flex items-center justify-between">
                    <span className="text-slate-400">Utilities (Power, Water, Gas):</span>
                    <span className="text-slate-400 italic">Tenant living commitment (usage-based)</span>
                  </div>
                </div>
              </div>

              <p className="mt-3 text-[11px] text-slate-400 leading-tight">
                * Maintenance and utility amounts vary by society and personal usage. RentFair never combines arbitrary defaults into an invented total.
              </p>
            </div>
          </div>
        </div>

        {/* PROPERTY SPECIFICATIONS & EXTRACTED ATTRIBUTES */}
        <div className="mt-6 font-sans">
          <h3 className="text-xs font-semibold text-slate-300 uppercase tracking-wider mb-3 flex items-center gap-2">
            <Home className="w-4 h-4 text-teal-400" aria-hidden="true" />
            Property Specifications & Attributes
          </h3>
          <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-2.5 text-xs">
            <div className="p-3 rounded-xl bg-rf-bg-primary/70 border border-rf-border">
              <span className="text-[10px] text-slate-400 uppercase tracking-wider block font-medium">BHK</span>
              <span className="font-bold text-white mt-0.5 block">{listing.bhk != null ? `${listing.bhk} BHK` : 'BHK N/A'}</span>
            </div>
            <div className="p-3 rounded-xl bg-rf-bg-primary/70 border border-rf-border">
              <span className="text-[10px] text-slate-400 uppercase tracking-wider block font-medium">Carpet Area</span>
              <span className="font-bold text-white mt-0.5 block">{formatArea(listing.carpetAreaSqft)}</span>
            </div>
            <div className="p-3 rounded-xl bg-rf-bg-primary/70 border border-rf-border">
              <span className="text-[10px] text-slate-400 uppercase tracking-wider block font-medium">Bathrooms</span>
              <span className="font-bold text-white mt-0.5 block">{listing.bathrooms != null ? `${listing.bathrooms} Bath` : 'Bath N/A'}</span>
            </div>
            <div className="p-3 rounded-xl bg-rf-bg-primary/70 border border-rf-border">
              <span className="text-[10px] text-slate-400 uppercase tracking-wider block font-medium">Property Type</span>
              <span className="font-bold text-white mt-0.5 block truncate">{listing.propertyType ? listing.propertyType.replace(/_/g, ' ') : 'Not Specified'}</span>
            </div>
            <div className="p-3 rounded-xl bg-rf-bg-primary/70 border border-rf-border">
              <span className="text-[10px] text-slate-400 uppercase tracking-wider block font-medium">Furnishing</span>
              <span className="font-bold text-white mt-0.5 block truncate">{listing.furnishing ? listing.furnishing.replace(/_/g, ' ') : 'Not Specified'}</span>
            </div>
            <div className="p-3 rounded-xl bg-rf-bg-primary/70 border border-rf-border">
              <span className="text-[10px] text-slate-400 uppercase tracking-wider block font-medium">Deposit</span>
              <span className="font-bold text-white mt-0.5 block truncate">{listing.depositAmount != null ? formatCurrency(listing.depositAmount) : 'Not Disclosed'}</span>
            </div>
          </div>
        </div>

        {/* LAYER 2: WHY THIS RESULT? (Plain-Language Explanation & Renter Guidance) */}
        <div className="mt-6 p-5 rounded-2xl bg-rf-bg-primary/80 border border-rf-border font-sans">
          <div className="flex items-center gap-2 mb-3">
            <Info className="w-4 h-4 text-teal-400" aria-hidden="true" />
            <h3 className="text-xs font-semibold text-slate-200 uppercase tracking-wider">
              Layer 2: Why This Result?
            </h3>
          </div>

          <p className="text-sm text-slate-200 leading-relaxed font-sans mb-4">
            {listing.fairnessExplanation || (
              <>
                Asking {formatCurrency(listing.rentAmount)} for this {listing.bhk != null ? `${listing.bhk} BHK ` : ''}property in {listing.locality} is evaluated against <strong className="text-white">{listing.comparableCount ?? baseline?.sampleSize ?? 0} comparable listings</strong> in the same locality.
              </>
            )}
          </p>

          <div className="p-3.5 rounded-xl bg-rf-surface border border-rf-border text-xs mb-4">
            <span className="font-semibold text-teal-300 block mb-1">Renter Guidance:</span>
            <span className="text-slate-300 leading-relaxed">
              {catStyles.recommendation}
            </span>
          </div>

          {/* Context & Data Limitations Chips */}
          <div className="pt-3 border-t border-rf-border/80 flex flex-wrap items-center gap-2 text-xs">
            <span className="text-[11px] text-slate-400 font-semibold">Data Context:</span>
            <span className="px-2.5 py-1 rounded-lg bg-slate-900 border border-slate-700/80 text-slate-300 text-[11px]">
              {listing.comparableCount != null && listing.comparableCount >= 5
                ? `Robust sample (${listing.comparableCount} comparable listings)`
                : listing.comparableCount != null && listing.comparableCount > 0
                ? `Limited sample (${listing.comparableCount} comparable listings)`
                : 'Insufficient comparables'}
            </span>
            <span className="px-2.5 py-1 rounded-lg bg-slate-900 border border-slate-700/80 text-slate-300 text-[11px]">
              {isRentAvailable ? 'Rent verified from source' : 'Price on request'}
            </span>
            <span className="px-2.5 py-1 rounded-lg bg-slate-900 border border-slate-700/80 text-slate-300 text-[11px]">
              {isAreaAvailable ? `Carpet area: ${formatArea(listing.carpetAreaSqft)}` : 'Area not specified in listing'}
            </span>
          </div>
        </div>

        {/* LAYER 3: DETAILED METHODOLOGY (Collapsible / Progressive Disclosure) */}
        <details className="mt-6 rounded-2xl bg-rf-bg-primary/50 border border-rf-border/80 overflow-hidden font-sans group">
          <summary className="p-4 sm:p-5 cursor-pointer select-none flex items-center justify-between text-xs font-semibold text-slate-300 hover:text-white transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-teal-400">
            <div className="flex items-center gap-2">
              <ShieldCheck className="w-4 h-4 text-teal-400 shrink-0" aria-hidden="true" />
              <span className="uppercase tracking-wider">Layer 3: Detailed Statistical Methodology & Data Quality</span>
            </div>
            <span className="text-[11px] text-teal-400 font-mono group-open:hidden">
              + Expand Methodology
            </span>
            <span className="text-[11px] text-slate-400 font-mono hidden group-open:inline">
              − Collapse
            </span>
          </summary>

          <div className="px-5 pb-5 pt-3 space-y-6 border-t border-rf-border/60">
            {/* Market Baseline Variance Audit */}
            <div>
              <h4 className="text-xs font-semibold text-slate-300 uppercase tracking-wider mb-3">
                Neighborhood Price Benchmark Audit
              </h4>
              <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 text-xs">
                {/* Property Rate */}
                <div className="p-4 rounded-xl bg-rf-surface border border-rf-border">
                  <span className="text-slate-400 block text-[11px] uppercase tracking-wider font-medium">Property Rate</span>
                  <span className="text-lg font-bold text-white mt-1 block tabular-nums">
                    {isRentAvailable ? (isAreaAvailable ? formatPricePerSqft(listing.pricePerSqft) : '₹/sqft unavailable') : 'Price on request'}
                  </span>
                  <span className="text-[11px] text-slate-400 mt-1 block">
                    {isAreaAvailable ? `Based on ${formatArea(listing.carpetAreaSqft)}` : 'Area not specified'}
                  </span>
                </div>

                {/* Benchmark Median Rate */}
                <div className="p-4 rounded-xl bg-rf-surface border border-rf-border">
                  <span className="text-slate-400 block text-[11px] uppercase tracking-wider font-medium">
                    {benchmarkMedian != null ? 'Comparable Benchmark' : 'Locality Median Rate'}
                  </span>
                  <span className="text-lg font-bold text-teal-300 mt-1 block tabular-nums">
                    {benchmarkMedian != null ? `${formatCurrency(benchmarkMedian)}/mo` : formatPricePerSqft(medianPricePerSqft)}
                  </span>
                  <span className="text-[11px] text-slate-400 mt-1 block">
                    {benchmarkMedian != null
                      ? `Based on ${listing.comparableCount ?? 'cluster'} comparable listings`
                      : `${listing.locality} ${listing.bhk != null ? `${listing.bhk} BHK` : ''} benchmark`}
                  </span>
                </div>

                {/* Calculated Variance */}
                <div className="p-4 rounded-xl bg-rf-surface border border-rf-border">
                  <span className="text-slate-400 block text-[11px] uppercase tracking-wider font-medium">
                    {benchmarkMedian != null ? 'Comparable Difference' : 'Median Difference'}
                  </span>
                  {priceDiff != null ? (
                    <>
                      <span
                        className={`text-lg font-bold mt-1 flex items-center gap-1 tabular-nums ${
                          isHigher ? 'text-amber-400' : isLower ? 'text-emerald-400' : 'text-sky-400'
                        }`}
                      >
                        {isHigher ? <TrendingUp className="w-4 h-4" aria-hidden="true" /> : isLower ? <TrendingDown className="w-4 h-4" aria-hidden="true" /> : <Minus className="w-4 h-4" aria-hidden="true" />}
                        {formatInr(Math.abs(priceDiff))}
                      </span>
                      <span className="text-[11px] text-slate-400 mt-1 block">
                        {isHigher ? 'Above comparable median' : isLower ? 'Below comparable median' : 'At exact comparable median'}
                      </span>
                    </>
                  ) : (
                    <span className="text-sm font-semibold text-slate-400 mt-1 block">
                      {localityMedian != null ? 'Comparable cluster benchmark unavailable' : 'Baseline Not Applicable'}
                    </span>
                  )}
                </div>
              </div>
            </div>

            {/* Data Quality / Provenance */}
            <div>
              <h4 className="text-[11px] font-semibold text-slate-400 uppercase tracking-wider mb-3 flex items-center gap-1.5 font-mono">
                <ShieldCheck className="w-3.5 h-3.5 text-teal-400" aria-hidden="true" />
                Data Provenance & Extraction Audit
              </h4>

              <div className="grid grid-cols-2 sm:grid-cols-6 gap-3 text-xs">
                {/* Price extraction */}
                <div className="col-span-1 sm:col-span-2 p-3 rounded-xl bg-rf-surface border border-rf-border">
                  <span className="text-slate-400 text-[10px] block uppercase font-medium">Price</span>
                  <div className="mt-1 flex items-center gap-1.5 font-semibold">
                    {isRentAvailable ? (
                      <span className="inline-flex items-center gap-1 text-emerald-400">
                        <Check className="w-3.5 h-3.5 shrink-0" aria-hidden="true" />
                        <span>Explicitly extracted</span>
                      </span>
                    ) : (
                      <span className="inline-flex items-center gap-1 text-rose-400">
                        <X className="w-3.5 h-3.5 shrink-0" aria-hidden="true" />
                        <span>Not extracted</span>
                      </span>
                    )}
                  </div>
                </div>

                {/* Area extraction */}
                <div className="col-span-1 sm:col-span-2 p-3 rounded-xl bg-rf-surface border border-rf-border">
                  <span className="text-slate-400 text-[10px] block uppercase font-medium">Area</span>
                  <div className="mt-1 flex items-center gap-1.5 font-semibold">
                    {isAreaAvailable ? (
                      <span className="inline-flex items-center gap-1 text-emerald-400">
                        <Check className="w-3.5 h-3.5 shrink-0" aria-hidden="true" />
                        <span>Explicitly extracted</span>
                      </span>
                    ) : (
                      <span className="inline-flex items-center gap-1 text-rose-400">
                        <X className="w-3.5 h-3.5 shrink-0" aria-hidden="true" />
                        <span>Not extracted</span>
                      </span>
                    )}
                  </div>
                </div>

                {/* Alignment analysis */}
                <div className="col-span-2 sm:col-span-2 p-3 rounded-xl bg-rf-surface border border-rf-border">
                  <span className="text-slate-400 text-[10px] block uppercase font-medium">Alignment analysis</span>
                  <div className="mt-1 flex items-center gap-1.5 font-semibold">
                    {isAssessed ? (
                      <span className="inline-flex items-center gap-1 text-emerald-400">
                        <Check className="w-3.5 h-3.5 shrink-0" aria-hidden="true" />
                        <span>Performed</span>
                      </span>
                    ) : (
                      <span className="inline-flex items-center gap-1 text-slate-400">
                        <Minus className="w-3.5 h-3.5 shrink-0" aria-hidden="true" />
                        <span>Not assessed</span>
                      </span>
                    )}
                  </div>
                </div>

                {/* Source */}
                <div className="col-span-2 sm:col-span-3 p-3 rounded-xl bg-rf-surface border border-rf-border">
                  <span className="text-slate-400 text-[10px] block uppercase font-medium">Source Portal</span>
                  <div className="mt-1 flex items-center gap-1.5 font-semibold">
                    <span className="inline-flex items-center gap-1 text-emerald-400">
                      <Check className="w-3.5 h-3.5 shrink-0" aria-hidden="true" />
                      <span className="whitespace-nowrap">{listing.sourcePlatform || 'Live search result'}</span>
                    </span>
                  </div>
                </div>

                {/* Retrieved */}
                <div className="col-span-2 sm:col-span-3 p-3 rounded-xl bg-rf-surface border border-rf-border">
                  <span className="text-slate-400 text-[10px] block uppercase font-medium">Retrieved</span>
                  <div className="mt-1 text-slate-300 font-semibold truncate">
                    {(() => {
                      try {
                        const rawDate = listing.retrievalTimestamp || listing.scrapedAt;
                        const d = new Date(rawDate);
                        return isNaN(d.getTime()) ? (rawDate || 'Current Session') : d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
                      } catch {
                        return 'Current Session';
                      }
                    })()}
                  </div>
                </div>
              </div>
            </div>

            {/* Legal & Methodology Notice */}
            <div className="p-3 rounded-lg bg-rf-surface border border-rf-border text-[11px] text-rf-text-muted leading-relaxed font-sans">
              <div className="flex items-start gap-2">
                <Info className="w-4 h-4 text-rf-text-muted shrink-0 mt-0.5" aria-hidden="true" />
                <span>
                  RentFair analyzes information returned by live Google search results. It does not independently verify property availability, physical condition, ownership, or landlord credibility. All comparative assessments reflect deterministic statistical alignment relative to currently scanned comparables.
                </span>
              </div>
            </div>
          </div>
        </details>

        {/* USER INTELLIGENCE FEEDBACK */}
        <div className="mt-6">
          <FeedbackWidget
            title="Was this analysis useful?"
            contextNotice={
              isUnassessed
                ? "The listing price wasn't available in the source result, so RentFair could not assess its market position."
                : undefined
            }
            storageKey={`rentfair_feedback_listing_${listing.id}`}
            improvementOptions={[
              'Market comparison',
              'Listing information',
              'Fairness explanation',
              'Search results',
              'Something else',
            ]}
          />
        </div>

        {/* 10. STICKY MODAL BOTTOM ACTION BAR */}
        <div className="sticky -bottom-5 sm:-bottom-7 lg:-bottom-8 -mx-5 sm:-mx-7 lg:-mx-8 mt-6 p-4 bg-rf-surface/95 backdrop-blur-md border-t border-rf-border flex flex-wrap items-center justify-between gap-3 z-30">
          <div className="flex items-center gap-2">
            {onToggleCompare && (
              <button
                type="button"
                onClick={() => onToggleCompare(listing)}
                className={`inline-flex items-center gap-1.5 px-3 py-2 rounded-xl text-xs font-semibold border transition-all focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rf-teal ${
                  isCompared
                    ? 'bg-teal-950 border-teal-700 text-rf-teal-bright shadow-sm'
                    : 'bg-rf-surface-elevated border-rf-border text-rf-text-secondary hover:text-rf-text-primary hover:border-rf-border-light'
                }`}
              >
                <Scale className="w-3.5 h-3.5" aria-hidden="true" />
                <span>{isCompared ? 'In Compare' : 'Add to Compare'}</span>
              </button>
            )}

            {onToggleSave && (
              <button
                type="button"
                onClick={() => onToggleSave(listing)}
                className={`inline-flex items-center gap-1.5 px-3 py-2 rounded-xl text-xs font-semibold border transition-all focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-amber-400 ${
                  isSaved
                    ? 'bg-amber-950/80 border-amber-700 text-amber-300 shadow-sm'
                    : 'bg-rf-surface-elevated border-rf-border text-rf-text-secondary hover:text-rf-text-primary hover:border-rf-border-light'
                }`}
              >
                <Bookmark className={`w-3.5 h-3.5 ${isSaved ? 'fill-current' : ''}`} aria-hidden="true" />
                <span>{isSaved ? 'Saved' : 'Save Property'}</span>
              </button>
            )}

            {onTestAffordability && isValidRent(listing.rentAmount) && (
              <button
                type="button"
                onClick={() => {
                  onClose();
                  onTestAffordability(listing);
                }}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-teal-500/20 hover:bg-teal-500 text-teal-300 hover:text-slate-950 font-bold text-xs border border-teal-500/40 transition shadow-sm"
              >
                <Scale className="w-3.5 h-3.5" aria-hidden="true" />
                <span>Test My Affordability</span>
              </button>
            )}

            {onOpenAdvisor && isValidRent(listing.rentAmount) && (
              <button
                type="button"
                onClick={() => {
                  onClose();
                  onOpenAdvisor(listing);
                }}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-purple-950/50 hover:bg-purple-900/70 text-purple-300 hover:text-white font-bold text-xs border border-purple-800/60 transition shadow-sm"
              >
                <Sparkles className="w-3.5 h-3.5 text-purple-400" aria-hidden="true" />
                <span>AI Advisor & Stress Test</span>
              </button>
            )}
          </div>

          <div className="flex items-center gap-2">
            {listing.sourceUrl && (
              <a
                href={listing.sourceUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-rf-surface-elevated hover:bg-rf-surface text-rf-text-primary text-xs font-semibold border border-rf-border transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rf-teal"
              >
                <span>Visit Original Listing</span>
                <ExternalLink className="w-3.5 h-3.5" aria-hidden="true" />
              </a>
            )}

            <button
              type="button"
              onClick={onClose}
              className="px-4 py-2 rounded-xl bg-rf-teal hover:bg-rf-teal-bright text-slate-950 font-bold text-xs transition-all shadow-subtle focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rf-teal"
            >
              Close
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
