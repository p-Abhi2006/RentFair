import type {
  RentalListing,
  MarketBaseline,
  SearchFilterParams,
  LocationComparisonRequest,
  LocationComparisonResponse,
} from '../types/rental';
import {
  ApiConnectionError,
  ApiRateLimitError,
  requestJson,
  resolveApiBaseUrl,
  type ViteEnvLike,
} from '../utils/apiClient.ts';

/**
 * ----------------------------------------------------------------------
 * RentFair API Service Layer
 * ----------------------------------------------------------------------
 * Connects the React UI to the live Spring Boot backend.
 * Reads VITE_API_BASE_URL or defaults dynamically to http://localhost:8080 in dev.
 * Never exposes SerpApi secrets to the browser.
 * Does not fall back to mock data on search errors or network failures.
 * ----------------------------------------------------------------------
 */

const runtimeEnv = (import.meta as ImportMeta & { env?: ViteEnvLike }).env;
export const API_BASE_URL: string = resolveApiBaseUrl(runtimeEnv);

export { ApiConnectionError, ApiRateLimitError };

export const rentalService = {
  /**
   * Search and filter rental listings via Spring Boot backend + SerpApi
   */
  async searchListings(
    params: Partial<SearchFilterParams> = {},
    options?: { signal?: AbortSignal }
  ): Promise<RentalListing[]> {
    const queryParams = new URLSearchParams();
    if (params.location) queryParams.set('location', params.location);
    if (params.bhk && params.bhk !== 'all') queryParams.set('bhk', params.bhk);
    if (params.propertyType && params.propertyType !== 'all') queryParams.set('propertyType', params.propertyType);
    if (params.furnishing && params.furnishing !== 'all') queryParams.set('furnishing', params.furnishing);
    if (params.minRent !== undefined && params.minRent !== null) queryParams.set('minRent', params.minRent.toString());
    if (params.maxRent) queryParams.set('maxRent', params.maxRent.toString());
    if (params.minArea) queryParams.set('minArea', params.minArea.toString());
    if (params.maxArea) queryParams.set('maxArea', params.maxArea.toString());
    if (params.sortBy) queryParams.set('sortBy', params.sortBy);

    return requestJson<RentalListing[]>(
      `/api/rentals/search?${queryParams.toString()}`,
      { signal: options?.signal },
      {
        baseUrl: API_BASE_URL,
        serviceLabel: 'Spring Boot backend',
        errorPrefix: 'Spring Boot backend error',
        rateLimitContext: 'Search rate limit reached',
      }
    );
  },

  /**
   * Fetch statistical market baseline for a locality and configuration
   */
  async getMarketBaseline(
    locality: string,
    bhk?: number | null,
    options?: { signal?: AbortSignal }
  ): Promise<MarketBaseline> {
    const queryParams = new URLSearchParams();
    if (locality) queryParams.set('locality', locality);
    if (bhk != null && bhk > 0) queryParams.set('bhk', bhk.toString());

    return requestJson<MarketBaseline>(
      `/api/v1/market-baseline?${queryParams.toString()}`,
      { signal: options?.signal },
      {
        baseUrl: API_BASE_URL,
        serviceLabel: 'Spring Boot backend',
        errorPrefix: 'Failed to fetch market baseline',
        rateLimitContext: 'Market baseline rate limit reached',
      }
    );
  },

  /**
   * Fetch single listing detail
   */
  async getListingById(
    id: string,
    options?: { signal?: AbortSignal }
  ): Promise<RentalListing | undefined> {
    return requestJson<RentalListing>(
      `/api/v1/rentals/${encodeURIComponent(id)}`,
      { signal: options?.signal },
      {
        baseUrl: API_BASE_URL,
        serviceLabel: 'Spring Boot backend',
        errorPrefix: 'Failed to fetch listing detail',
        rateLimitContext: 'Listing detail rate limit reached',
      }
    );
  },

  /**
   * Fetch listings for comparison
   */
  async getComparisonListings(
    ids: string[],
    options?: { signal?: AbortSignal }
  ): Promise<RentalListing[]> {
    if (ids.length === 0) return [];
    return requestJson<RentalListing[]>(
      `/api/v1/rentals/compare?ids=${encodeURIComponent(ids.join(','))}`,
      { signal: options?.signal },
      {
        baseUrl: API_BASE_URL,
        serviceLabel: 'Spring Boot backend',
        errorPrefix: 'Comparison request failed',
        rateLimitContext: 'Comparison rate limit reached',
      }
    );
  },

  /**
   * Compare rental markets across 2 to 5 locations via Spring Boot multi-locality engine
   */
  async compareMarkets(
    request: LocationComparisonRequest,
    options?: { signal?: AbortSignal }
  ): Promise<LocationComparisonResponse> {
    return requestJson<LocationComparisonResponse>(
      '/api/v1/market-comparison',
      {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify(request),
        signal: options?.signal,
      },
      {
        baseUrl: API_BASE_URL,
        serviceLabel: 'Spring Boot backend',
        errorPrefix: 'Market comparison failed',
        rateLimitContext: 'Market comparison rate limit exceeded',
      }
    );
  },
};
