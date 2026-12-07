export interface BackendErrorPayload {
  status?: number;
  error?: string;
  message?: string;
  path?: string;
  details?: string[];
}

export interface ApiConnectionErrorOptions {
  status?: number;
  isHtmlFallback?: boolean;
}

export interface ApiRateLimitErrorOptions {
  retryAfterSeconds?: number;
  details?: string[];
}

export interface ApiHttpErrorOptions {
  status: number;
  details?: string[];
}

export class ApiConnectionError extends Error {
  readonly status?: number;
  readonly isHtmlFallback: boolean;

  constructor(message: string, options?: ApiConnectionErrorOptions) {
    super(message);
    this.name = 'ApiConnectionError';
    this.status = options?.status;
    this.isHtmlFallback = options?.isHtmlFallback ?? false;
  }
}

export class ApiRateLimitError extends Error {
  readonly status: number = 429;
  readonly retryAfterSeconds?: number;
  readonly details?: string[];

  constructor(message: string, options?: ApiRateLimitErrorOptions) {
    super(message);
    this.name = 'ApiRateLimitError';
    this.retryAfterSeconds = options?.retryAfterSeconds;
    this.details = options?.details;
  }
}

export class ApiHttpError extends Error {
  readonly status: number;
  readonly details?: string[];

  constructor(message: string, options: ApiHttpErrorOptions) {
    super(message);
    this.name = 'ApiHttpError';
    this.status = options.status;
    this.details = options.details;
  }
}

export interface ViteEnvLike {
  VITE_API_BASE_URL?: string;
  DEV?: boolean;
}

/**
 * Resolves the backend API base URL from Vite environment settings without failing
 * in non-Vite runtimes (e.g. Node unit tests). Intentional same-origin relative paths ('')
 * are preserved for production static deployments served directly by Spring Boot.
 */
export function resolveApiBaseUrl(env?: ViteEnvLike | null): string {
  const configured = env?.VITE_API_BASE_URL;
  if (typeof configured === 'string' && configured.trim() !== '') {
    return configured.trim().replace(/\/+$/, '');
  }
  return env?.DEV ? 'http://localhost:8080' : '';
}

function getRuntimeApiBaseUrl(): string {
  const metaEnv = (import.meta as ImportMeta & { env?: ViteEnvLike }).env;
  return resolveApiBaseUrl(metaEnv);
}

/**
 * Checks whether a Content-Type header represents JSON (including application/json,
 * application/problem+json, and +json structured syntax suffixes).
 */
export function isJsonContentType(contentType: string | null | undefined): boolean {
  if (!contentType || typeof contentType !== 'string') {
    return false;
  }
  const mimeType = contentType.split(';', 1)[0].trim().toLowerCase();
  return (
    mimeType === 'application/json' ||
    mimeType === 'application/problem+json' ||
    mimeType.endsWith('+json')
  );
}

/**
 * Checks whether a Content-Type header explicitly indicates an HTML document.
 */
export function isHtmlContentType(contentType: string | null | undefined): boolean {
  if (!contentType || typeof contentType !== 'string') {
    return false;
  }
  const mimeType = contentType.split(';', 1)[0].trim().toLowerCase();
  return mimeType === 'text/html' || mimeType === 'application/xhtml+xml';
}

/**
 * Sniffs common HTML document prefixes returned by SPA catch-all rewrites or proxy error pages.
 */
export function looksLikeHtmlPayload(rawText: string): boolean {
  const trimmed = rawText.trimStart().toLowerCase();
  return (
    trimmed.startsWith('<!doctype html') ||
    trimmed.startsWith('<html') ||
    trimmed.startsWith('<head') ||
    trimmed.startsWith('<body') ||
    trimmed.startsWith('<!doctype')
  );
}

/**
 * Normalizes backend details[] into non-empty strings.
 */
export function extractErrorDetails(
  errorJson: BackendErrorPayload | null | undefined
): string[] {
  if (!errorJson || !Array.isArray(errorJson.details)) {
    return [];
  }
  return errorJson.details
    .filter((d): d is string => typeof d === 'string' && d.trim().length > 0)
    .map((d) => d.trim());
}

/**
 * Formats a backend error payload preserving both main message and details[].
 */
export function formatBackendErrorMessage(
  errorJson: BackendErrorPayload | null | undefined,
  fallbackText: string
): string {
  if (!errorJson) {
    return fallbackText;
  }
  const mainMsg =
    typeof errorJson.message === 'string' && errorJson.message.trim().length > 0
      ? errorJson.message.trim()
      : fallbackText;
  const details = extractErrorDetails(errorJson);
  if (details.length > 0) {
    const detailsStr = details.join('; ');
    return mainMsg ? `${mainMsg} (${detailsStr})` : detailsStr;
  }
  return mainMsg;
}

/**
 * Parses numeric seconds or HTTP-date values from a Retry-After header.
 *
 * Numeric `'0'` and past HTTP-dates both resolve consistently to `0` seconds
 * (immediate retry). Invalid or missing values return `undefined`.
 */
export function parseRetryAfterSeconds(
  retryAfterHeader: string | null | undefined
): number | undefined {
  if (!retryAfterHeader || typeof retryAfterHeader !== 'string') {
    return undefined;
  }
  const trimmed = retryAfterHeader.trim();
  if (!trimmed) {
    return undefined;
  }
  if (/^\d+$/.test(trimmed)) {
    const seconds = Number.parseInt(trimmed, 10);
    return Number.isFinite(seconds) ? seconds : undefined;
  }
  if (/^[+-]\d+$/.test(trimmed)) {
    return undefined;
  }
  const parsedDateMs = Date.parse(trimmed);
  if (Number.isFinite(parsedDateMs)) {
    return Math.max(0, Math.ceil((parsedDateMs - Date.now()) / 1000));
  }
  return undefined;
}

function buildHtmlFallbackError(
  status: number,
  serviceLabel: string,
  baseUrl: string
): ApiConnectionError {
  const target = baseUrl || 'same-origin /api';
  return new ApiConnectionError(
    `Cannot connect to ${serviceLabel} at ${target}: received an HTML page instead of JSON. Ensure the backend API is running or configure VITE_API_BASE_URL for standalone production deployments.`,
    { status, isHtmlFallback: true }
  );
}

function tryParseJson<T>(rawText: string): { ok: true; value: T } | { ok: false } {
  try {
    return { ok: true, value: JSON.parse(rawText) as T };
  } catch {
    return { ok: false };
  }
}

export interface ApiRequestOptions {
  baseUrl?: string;
  serviceLabel?: string;
  errorPrefix?: string;
  fallbackErrorText?: string;
  rateLimitContext?: string;
}

/**
 * Parses a Fetch Response safely without consuming the body more than once,
 * catching HTML fallback responses, non-JSON/empty responses, HTTP 429 rate limits
 * (preserving Retry-After), and structured backend error payloads (message + details[]).
 */
export async function parseApiResponse<T>(
  response: Response,
  options: ApiRequestOptions = {}
): Promise<T> {
  const baseUrl = options.baseUrl ?? '';
  const serviceLabel = options.serviceLabel ?? 'Spring Boot backend';
  const errorPrefix = options.errorPrefix ?? `${serviceLabel} error`;
  const contentType = response.headers?.get?.('content-type') ?? '';
  let rawText = '';
  try {
    rawText = await response.text();
  } catch (readError: unknown) {
    if ((readError as { name?: string } | null | undefined)?.name === 'AbortError') {
      throw readError;
    }
    rawText = '';
  }
  const trimmed = rawText.trim();

  // Detect HTML SPA fallback (e.g. Vercel index.html catch-all or HTML proxy gateway error)
  if (
    isHtmlContentType(contentType) ||
    (!isJsonContentType(contentType) && looksLikeHtmlPayload(trimmed))
  ) {
    throw buildHtmlFallbackError(response.status, serviceLabel, baseUrl);
  }

  if (!response.ok) {
    const canTryJson =
      trimmed.length > 0 &&
      (isJsonContentType(contentType) || trimmed.startsWith('{') || trimmed.startsWith('['));
    const parsedError = canTryJson ? tryParseJson<BackendErrorPayload>(rawText) : { ok: false as const };
    const errorJson = parsedError.ok && parsedError.value && typeof parsedError.value === 'object'
      ? parsedError.value
      : null;
    const details = extractErrorDetails(errorJson);

    if (response.status === 429) {
      const retryAfterSeconds = parseRetryAfterSeconds(response.headers?.get?.('Retry-After'));
      const hasPositiveDelay = retryAfterSeconds !== undefined && retryAfterSeconds > 0;
      const waitClause = hasPositiveDelay
        ? ` Please wait ${retryAfterSeconds}s before retrying.`
        : '';
      const rawMsg = formatBackendErrorMessage(errorJson, '');

      let message: string;
      if (rawMsg) {
        const lower = rawMsg.toLowerCase();
        const hasRateWord = lower.includes('rate limit') || lower.includes('quota');
        const prefixed = hasRateWord ? rawMsg : `Rate limit exceeded: ${rawMsg}`;
        const hasExplicitDelay =
          hasPositiveDelay &&
          new RegExp(
            `\\b(?:retry\\s+after|wait(?:\\s+at\\s+least)?|try\\s+again\\s+in)\\s+${retryAfterSeconds}\\s*(?:s|sec|secs|second|seconds)\\b`,
            'i'
          ).test(rawMsg);
        message = !hasPositiveDelay || hasExplicitDelay ? prefixed : `${prefixed}${waitClause}`;
      } else {
        const contextLabel = options.rateLimitContext ?? 'API rate limit exceeded';
        const fallbackRetryHint =
          waitClause || (retryAfterSeconds === 0 ? ' Please retry shortly.' : ' Please retry later.');
        message = `${contextLabel} (429).${fallbackRetryHint}`;
      }

      throw new ApiRateLimitError(message, {
        retryAfterSeconds,
        details: details.length > 0 ? details : undefined,
      });
    }

    const fallback =
      options.fallbackErrorText ||
      response.statusText ||
      (trimmed && !trimmed.startsWith('{') && !trimmed.startsWith('[')
        ? trimmed.slice(0, 200)
        : '') ||
      'Request failed';
    const formatted = formatBackendErrorMessage(errorJson, fallback);
    throw new ApiHttpError(`${errorPrefix} (${response.status}): ${formatted}`, {
      status: response.status,
      details: details.length > 0 ? details : undefined,
    });
  }

  // Successful HTTP 2xx checks: require valid JSON content-type and non-empty valid JSON body
  if (!isJsonContentType(contentType)) {
    throw new Error(
      `Unexpected non-JSON API response from ${serviceLabel} (${response.status}, Content-Type: ${contentType || 'missing'}).`
    );
  }

  if (trimmed.length === 0) {
    throw new Error(
      `Empty response body received from ${serviceLabel} (${response.status}) where JSON was expected.`
    );
  }

  const parsed = tryParseJson<T>(rawText);
  if (!parsed.ok) {
    throw new Error(
      `Malformed JSON response received from ${serviceLabel} (${response.status}).`
    );
  }

  return parsed.value;
}

/**
 * Executes a JSON fetch request with unified AbortError preservation, network-connection
 * wrapping, HTML fallback detection, and backend error / 429 normalization.
 */
export async function requestJson<T>(
  path: string,
  init: RequestInit = {},
  options: ApiRequestOptions = {}
): Promise<T> {
  const baseUrl = options.baseUrl !== undefined ? options.baseUrl : getRuntimeApiBaseUrl();
  const serviceLabel = options.serviceLabel ?? 'Spring Boot backend';
  const targetUrl = `${baseUrl}${path}`;

  let response: Response;
  try {
    response = await fetch(targetUrl, init);
  } catch (networkError: unknown) {
    if ((networkError as { name?: string } | null | undefined)?.name === 'AbortError') {
      throw networkError;
    }
    throw new ApiConnectionError(
      `Cannot connect to ${serviceLabel} at ${baseUrl || 'same-origin /api'}. Ensure the backend service is running.`
    );
  }

  return parseApiResponse<T>(response, { ...options, baseUrl });
}
