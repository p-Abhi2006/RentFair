export interface ProvenanceBadgeDisplay {
  isGemini: boolean;
  label: string;
}

const VALID_GEMINI_MODEL_PATTERN = /^gemini(?:-[a-z0-9.]+)*$/i;

/**
 * Resolves the UI badge provider state and display label from backend-supplied
 * provenance and model metadata without hardcoding a default Gemini model version.
 */
export function resolveProvenanceBadge(
  provenance: string | null | undefined,
  modelName?: string | null
): ProvenanceBadgeDisplay {
  const normalizedProvenance = typeof provenance === 'string' ? provenance.trim() : '';

  if (normalizedProvenance !== 'GEMINI_AI') {
    return {
      isGemini: false,
      label: 'RULE-BASED FALLBACK',
    };
  }

  const trimmedModel = typeof modelName === 'string' ? modelName.trim() : '';
  if (trimmedModel.length > 0 && VALID_GEMINI_MODEL_PATTERN.test(trimmedModel)) {
    return {
      isGemini: true,
      label: trimmedModel.replace(/[-_]+/g, ' ').toUpperCase(),
    };
  }

  return {
    isGemini: true,
    label: 'GEMINI AI',
  };
}
