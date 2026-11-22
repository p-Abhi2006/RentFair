import React from 'react';
import { FairnessCategory } from '../../types/rental';
import { getFairnessColorDetails, formatVariance, isValidFairnessScore } from '../../utils/formatters';

interface FairnessScoreGaugeProps {
  score?: number | null;
  category?: FairnessCategory | null;
  variancePercentage?: number | null;
  size?: 'sm' | 'md' | 'lg';
  showLabel?: boolean;
  showVariance?: boolean;
}

export const FairnessScoreGauge: React.FC<FairnessScoreGaugeProps> = ({
  score,
  category,
  variancePercentage,
  size = 'md',
  showLabel = true,
  showVariance = false,
}) => {
  const hasScore = isValidFairnessScore(score);
  const isAssessed = hasScore && category != null;
  const details = getFairnessColorDetails(isAssessed ? category : null);
  const hasVariance = variancePercentage != null && !isNaN(variancePercentage) && isFinite(variancePercentage);
  const variance = formatVariance(variancePercentage);
  const validScore = isAssessed ? Math.min(Math.max(Math.round(score), 0), 100) : null;

  // Gauge sizing parameters
  const dimensions = {
    sm: { width: 56, stroke: 4.5, radius: 23, fontSize: 'text-xs', labelSize: 'text-[9px]' },
    md: { width: 84, stroke: 6, radius: 36, fontSize: 'text-lg', labelSize: 'text-[11px]' },
    lg: { width: 124, stroke: 8, radius: 52, fontSize: 'text-2xl', labelSize: 'text-xs' },
  }[size];

  const circumference = 2 * Math.PI * dimensions.radius;
  // Arc calculation: 75% arc gauge (from 135deg to 405deg, leaving a 90deg gap at bottom)
  const arcLength = circumference * 0.75;
  // Progress calculation: preserves actual numerical score; for score 0 when assessed,
  // maintains a subtle round accent cap at the gauge baseline so the category color is visible.
  const strokeDashoffset = validScore != null
    ? (validScore === 0
        ? arcLength - 0.5 // Baseline accent cap at 0 without falsely representing progress
        : arcLength - (arcLength * validScore) / 100)
    : arcLength;

  // Arc color strictly derived from the authoritative backend category (never inferred from score alone)
  const strokeColor = isAssessed ? details.strokeColor : '#64748b';

  return (
    <div
      className="inline-flex flex-col items-center justify-center text-center"
      role="meter"
      aria-valuenow={validScore != null ? validScore : undefined}
      aria-valuemin={0}
      aria-valuemax={100}
      aria-label={`Market Price Alignment: ${validScore != null ? `${validScore} out of 100` : 'Unassessed'}, ${details.label}`}
      title="Market Price Alignment: Shows how closely this property's rent matches typical rent for comparable properties. It does not measure property quality or listing authenticity."
    >
      <div className="relative inline-flex items-center justify-center">
        <svg
          width={dimensions.width}
          height={dimensions.width}
          viewBox={`0 0 ${dimensions.width} ${dimensions.width}`}
          className="transform -rotate-[135deg] overflow-visible"
        >
          {/* Background track arc */}
          <circle
            cx={dimensions.width / 2}
            cy={dimensions.width / 2}
            r={dimensions.radius}
            fill="none"
            stroke="#24324A"
            strokeWidth={dimensions.stroke}
            strokeDasharray={`${arcLength} ${circumference}`}
            strokeLinecap="round"
          />
          {/* Progress arc */}
          <circle
            cx={dimensions.width / 2}
            cy={dimensions.width / 2}
            r={dimensions.radius}
            fill="none"
            stroke={strokeColor}
            strokeWidth={dimensions.stroke}
            strokeDasharray={`${arcLength} ${circumference}`}
            strokeDashoffset={strokeDashoffset}
            strokeLinecap="round"
            className="transition-all duration-500 ease-out"
          />
        </svg>

        {/* Center score readout */}
        <div className="absolute inset-0 flex flex-col items-center justify-center pt-1 select-none pointer-events-none">
          {validScore != null ? (
            <div className="flex flex-col items-center leading-none">
              <span className={`font-mono font-bold ${isAssessed ? details.badgeText : 'text-slate-400'} tabular-nums ${dimensions.fontSize}`}>
                {validScore}
              </span>
              <span className="text-[9px] font-mono text-slate-400 mt-0.5">/100</span>
            </div>
          ) : (
            <span className="font-mono text-xs font-semibold text-slate-400">N/A</span>
          )}
        </div>
      </div>

      {/* Optional Label / Category */}
      {showLabel && (
        <div className="mt-1.5 flex flex-col items-center">
          <span
            className={`font-semibold tracking-wide ${details.badgeText} ${dimensions.labelSize}`}
          >
            {details.shortLabel}
          </span>
          {showVariance && hasVariance && (
            <span className="text-[10px] font-mono text-slate-400 mt-0.5">
              {variance.text}
            </span>
          )}
        </div>
      )}
    </div>
  );
};
