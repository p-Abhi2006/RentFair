export type FeedbackRating = 'yes' | 'no';

export interface FeedbackPayload {
  rating: FeedbackRating;
  categories?: string[];
  comment?: string;
  timestamp: string;
  type: 'demo_local_feedback';
}

export interface FeedbackPayloadOptions {
  categories?: string[];
  comment?: string;
  timestamp?: string;
}

/**
 * Creates a normalized local feedback payload for storage.
 */
export function createFeedbackPayload(
  rating: FeedbackRating,
  options: FeedbackPayloadOptions = {}
): FeedbackPayload {
  const payload: FeedbackPayload = {
    rating,
    timestamp: options.timestamp ?? new Date().toISOString(),
    type: 'demo_local_feedback',
  };

  if (options.categories !== undefined) {
    payload.categories = [...options.categories];
  }
  if (options.comment !== undefined) {
    payload.comment = options.comment.trim();
  }

  return payload;
}

/**
 * Parses a stored feedback entry safely, returning null for malformed or invalid records.
 */
export function parseStoredFeedback(raw: string | null | undefined): FeedbackPayload | null {
  if (typeof raw !== 'string' || raw.trim().length === 0) {
    return null;
  }
  try {
    const parsed: unknown = JSON.parse(raw);
    if (parsed === null || typeof parsed !== 'object' || Array.isArray(parsed)) {
      return null;
    }
    const candidate = parsed as Record<string, unknown>;
    if (candidate.rating !== 'yes' && candidate.rating !== 'no') {
      return null;
    }
    return {
      rating: candidate.rating,
      categories: Array.isArray(candidate.categories)
        ? candidate.categories.filter((c): c is string => typeof c === 'string')
        : undefined,
      comment: typeof candidate.comment === 'string' ? candidate.comment : undefined,
      timestamp: typeof candidate.timestamp === 'string' ? candidate.timestamp : '',
      type: 'demo_local_feedback',
    };
  } catch {
    return null;
  }
}

/**
 * Formats confirmation banner text consistently for recorded yes/no feedback.
 */
export function formatFeedbackConfirmation(rating: FeedbackRating | null): string {
  const suffix = rating ? ` (${rating === 'yes' ? 'Helpful' : 'Feedback noted'})` : '';
  return `Thanks — that helps us improve RentFair.${suffix}`;
}

/**
 * Persists feedback payload into Web Storage safely.
 */
export function persistFeedback(
  storage: Pick<Storage, 'setItem'> | null | undefined,
  storageKey: string,
  payload: FeedbackPayload
): void {
  try {
    storage?.setItem(storageKey, JSON.stringify(payload));
  } catch {
    // Silently handle storage limits or restricted environments
  }
}

/**
 * Records a negative ('no') rating when the user skips submitting optional improvement details.
 */
export function skipFeedbackDetails(
  storage: Pick<Storage, 'setItem'> | null | undefined,
  storageKey: string
): FeedbackPayload {
  const payload = createFeedbackPayload('no');
  persistFeedback(storage, storageKey, payload);
  return payload;
}
