import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import {
  MAX_AREA_SQFT,
  MAX_LOCATION_LENGTH,
  parseOptionalAreaField,
  validateComparisonLocation,
  validateMarketCompareSubmission,
} from '../src/utils/marketCompareValidation.ts';
import {
  hasPopulatedBaseline,
  resolveLoadingLocality,
  resolveOverviewViewState,
} from '../src/utils/overviewState.ts';
import { createRequestGuard, isAbortError } from '../src/utils/requestLifecycle.ts';
import type { LocationComparisonRequest, MarketBaseline } from '../src/types/rental.ts';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const rootDir = path.resolve(__dirname, '..');

describe('Phase 2C-D — Market Compare Validation & Overview Loading Reliability', () => {
  describe('Market Compare validation production helpers (marketCompareValidation.ts)', () => {
    it('validates comparison locations against blank, punctuation-only, control chars, and length limits', () => {
      assert.deepEqual(validateComparisonLocation('  Whitefield  '), {
        valid: true,
        normalized: 'Whitefield',
      });
      assert.deepEqual(validateComparisonLocation('Sector 14, Gurgaon'), {
        valid: true,
        normalized: 'Sector 14, Gurgaon',
      });

      for (const bad of ['', '   ', '---', '...', '!!!', 'Bad\u0007Name', 'A'.repeat(MAX_LOCATION_LENGTH + 1)]) {
        const res = validateComparisonLocation(bad);
        assert.equal(res.valid, false, `Expected invalid location for ${JSON.stringify(bad)}`);
      }
    });

    it('parses optional area fields cleanly: preserves undefined for blank, permits valid 0, rejects negative/decimals/oversized', () => {
      assert.deepEqual(parseOptionalAreaField('', 'Minimum area'), {
        valid: true,
        value: undefined,
      });
      assert.deepEqual(parseOptionalAreaField('   ', 'Maximum area'), {
        valid: true,
        value: undefined,
      });
      assert.deepEqual(parseOptionalAreaField('0', 'Minimum area'), {
        valid: true,
        value: 0,
      });
      assert.deepEqual(parseOptionalAreaField(String(MAX_AREA_SQFT), 'Maximum area'), {
        valid: true,
        value: MAX_AREA_SQFT,
      });

      for (const badArea of ['-1', '-500', '1200.5', '12abc', '1e4', String(MAX_AREA_SQFT + 1)]) {
        const res = parseOptionalAreaField(badArea, 'Minimum area');
        assert.equal(res.valid, false, `Expected invalid area for ${JSON.stringify(badArea)}`);
      }
    });

    it('validates complete Market Compare submission before API dispatch and normalizes request DTO', () => {
      // Valid submission with minArea = 0 and bhk = 'all'
      const validRes = validateMarketCompareSubmission({
        selectedLocations: ['Whitefield', 'Indiranagar'],
        bhk: 'all',
        propertyType: 'APARTMENT',
        furnishing: 'all',
        minArea: '0',
        maxArea: '1800',
      });
      assert.equal(validRes.valid, true);
      if (validRes.valid) {
        assert.deepEqual(validRes.request, {
          locations: ['Whitefield', 'Indiranagar'],
          bhk: null,
          propertyType: 'APARTMENT',
          furnishing: undefined,
          minArea: 0,
          maxArea: 1800,
        });
      }

      // Fewer than 2 distinct locations (case-insensitive duplicate collapses cleanly)
      const dupCollapse = validateMarketCompareSubmission({
        selectedLocations: ['Whitefield', '  whitefield  '],
        bhk: '2',
        propertyType: 'all',
        furnishing: 'all',
        minArea: '',
        maxArea: '',
      });
      assert.equal(dupCollapse.valid, false);
      if (!dupCollapse.valid) {
        assert.equal(dupCollapse.field, 'locations');
      }

      // More than 5 locations
      const tooMany = validateMarketCompareSubmission({
        selectedLocations: ['A1', 'B2', 'C3', 'D4', 'E5', 'F6'],
        bhk: '2',
        propertyType: 'all',
        furnishing: 'all',
        minArea: '',
        maxArea: '',
      });
      assert.equal(tooMany.valid, false);

      // Invalid BHK
      const badBhk = validateMarketCompareSubmission({
        selectedLocations: ['Whitefield', 'Indiranagar'],
        bhk: '21',
        propertyType: 'all',
        furnishing: 'all',
        minArea: '',
        maxArea: '',
      });
      assert.equal(badBhk.valid, false);
      if (!badBhk.valid) {
        assert.equal(badBhk.field, 'bhk');
      }

      // Cross-field minArea > maxArea
      const invertedRange = validateMarketCompareSubmission({
        selectedLocations: ['Whitefield', 'Indiranagar'],
        bhk: '2',
        propertyType: 'all',
        furnishing: 'all',
        minArea: '2000',
        maxArea: '1200',
      });
      assert.equal(invertedRange.valid, false);
      if (!invertedRange.valid) {
        assert.equal(invertedRange.field, 'minArea');
        assert.match(invertedRange.message, /cannot be greater than maximum area/i);
      }
    });
  });

  describe('Overview state resolution production helpers (overviewState.ts)', () => {
    it('resolves mutually exclusive Overview states so loading never leaks stale/empty baseline sections', () => {
      // Loading takes priority even when searchError or empty baseline would otherwise fall through
      assert.equal(
        resolveOverviewViewState({
          isSearching: true,
          searchError: 'Old error',
          isDemoMode: false,
          listingsCount: 0,
          baselineLocality: 'Whitefield',
        }),
        'loading'
      );

      // Error takes priority over results/welcome in live mode when not searching
      assert.equal(
        resolveOverviewViewState({
          isSearching: false,
          searchError: 'Connection refused',
          isDemoMode: false,
          listingsCount: 4,
          baselineLocality: 'Indiranagar',
        }),
        'error'
      );

      // Demo mode overrides searchError
      assert.equal(
        resolveOverviewViewState({
          isSearching: false,
          searchError: 'Connection refused',
          isDemoMode: true,
          listingsCount: 6,
          baselineLocality: 'Whitefield',
        }),
        'results'
      );

      // Untouched initial landing state -> welcome
      assert.equal(
        resolveOverviewViewState({
          isSearching: false,
          searchError: null,
          isDemoMode: false,
          listingsCount: 0,
          baselineLocality: '',
        }),
        'welcome'
      );

      // Legitimate empty search result with populated locality -> results (renders EmptyState, not Error/Welcome)
      assert.equal(
        resolveOverviewViewState({
          isSearching: false,
          searchError: null,
          isDemoMode: false,
          listingsCount: 0,
          baselineLocality: 'Yelahanka',
        }),
        'results'
      );
    });

    it('resolves active loading locality and distinguishes populated vs empty baseline', () => {
      assert.equal(resolveLoadingLocality('Indiranagar, Bangalore', 'Whitefield'), 'Indiranagar, Bangalore');
      assert.equal(resolveLoadingLocality('   ', 'Whitefield'), 'Whitefield');
      assert.equal(resolveLoadingLocality('', ''), 'Target Locality');

      const emptyBase: MarketBaseline = {
        locality: 'Whitefield',
        bhk: 2,
        sampleSize: 0,
        medianRent: null,
        averageRent: null,
        medianPricePerSqft: null,
        rentIqr: null,
        priceDistribution: [],
        generatedAt: '',
        isPrototypeBaseline: false,
      };
      assert.equal(hasPopulatedBaseline(emptyBase), false);
      assert.equal(hasPopulatedBaseline({ ...emptyBase, generatedAt: '2026-12-08T10:00:00Z' }), true);
      assert.equal(hasPopulatedBaseline({ ...emptyBase, medianRent: 32000 }), true);
    });
  });

  describe('Async lifecycle simulations: Market Compare stale suppression & Overview partial failure', () => {
    it('prevents invalid Market Compare requests, cancels in-flight responses on input edits, and blocks out-of-order overwrites', async () => {
      const guard = createRequestGuard();
      let apiCallCount = 0;
      let comparisonData: string | null = 'sample-data';
      let isSampleComparison = true;
      let isLoading = false;
      let error: string | null = null;

      const submitCompare = async (
        minArea: string,
        fetcher: (req: LocationComparisonRequest, signal: AbortSignal) => Promise<string>
      ) => {
        const validation = validateMarketCompareSubmission({
          selectedLocations: ['Whitefield', 'Indiranagar'],
          bhk: '2',
          propertyType: 'all',
          furnishing: 'all',
          minArea,
          maxArea: '1800',
        });
        if (!validation.valid) {
          error = validation.message;
          return;
        }
        const { seq, signal } = guard.begin();
        isLoading = true;
        error = null;
        try {
          apiCallCount += 1;
          const res = await fetcher(validation.request, signal);
          if (!signal.aborted && guard.isCurrent(seq)) {
            comparisonData = res;
            isSampleComparison = false;
          }
        } catch (err: any) {
          if (!isAbortError(err) && guard.isCurrent(seq)) {
            error = err.message;
          }
        } finally {
          if (guard.isCurrent(seq)) {
            isLoading = false;
          }
        }
      };

      // Invalid minArea must never invoke API
      await submitCompare('-200', async () => 'unexpected');
      assert.equal(apiCallCount, 0);
      assert.equal(isSampleComparison, true);
      assert.match(error ?? '', /cannot be negative/i);

      // Failed live request preserves existing sample data + provenance so retry stays possible
      await submitCompare('600', async () => {
        throw new Error('503 Unavailable');
      });
      assert.equal(apiCallCount, 1);
      assert.equal(comparisonData, 'sample-data');
      assert.equal(isSampleComparison, true);
      assert.equal(error, '503 Unavailable');
      assert.equal(isLoading, false);

      // Overlapping submissions: older slow request is superseded when input changes & new request runs
      let resolveOld!: (v: string) => void;
      const oldTask = submitCompare('700', () => new Promise<string>((r) => {
        resolveOld = r;
      }));

      // Input change cancels in-flight older request and clears stale data immediately
      guard.cancel();
      comparisonData = null;
      isSampleComparison = false;
      isLoading = false;

      const freshTask = submitCompare('900', async () => 'fresh-900-sqft-result');
      await freshTask;

      resolveOld('stale-700-sqft-result');
      await oldTask;

      assert.equal(comparisonData, 'fresh-900-sqft-result');
      assert.equal(isLoading, false);
    });

    it('preserves prior Overview data when searchListings fails and commits listings with baselineError on baseline partial failure', async () => {
      let listings = ['old-indiranagar-1'];
      let baselineLocality = 'Indiranagar';
      let baselineError: string | null = null;
      let searchError: string | null = null;
      let isLoading = false;
      let seq = 0;

      const simulateLoadData = async (
        loc: string,
        searchImpl: () => Promise<string[]>,
        baselineImpl: () => Promise<string>
      ) => {
        const mySeq = ++seq;
        isLoading = true;
        searchError = null;
        baselineError = null;
        try {
          const nextListings = await searchImpl();
          if (mySeq !== seq) return false;
          let nextBaselineLoc = loc;
          try {
            nextBaselineLoc = await baselineImpl();
            if (mySeq !== seq) return false;
          } catch (err: any) {
            if (mySeq !== seq) return false;
            baselineError = err.message;
          }
          listings = nextListings;
          baselineLocality = nextBaselineLoc;
          return true;
        } catch (err: any) {
          if (mySeq !== seq) return false;
          searchError = err.message;
          return false;
        } finally {
          if (mySeq === seq) isLoading = false;
        }
      };

      // Case 1: searchListings fails -> previously valid Indiranagar listings & baseline stay intact
      const failedSearch = await simulateLoadData(
        'Whitefield',
        async () => {
          throw new Error('Backend offline');
        },
        async () => 'Whitefield'
      );
      assert.equal(failedSearch, false);
      assert.deepEqual(listings, ['old-indiranagar-1']);
      assert.equal(baselineLocality, 'Indiranagar');
      assert.equal(searchError, 'Backend offline');
      assert.equal(isLoading, false);

      // Case 2: searchListings succeeds, getMarketBaseline fails -> listings commit with recoverable baselineError
      const partialSuccess = await simulateLoadData(
        'Whitefield',
        async () => ['wf-1', 'wf-2'],
        async () => {
          throw new Error('Baseline timeout');
        }
      );
      assert.equal(partialSuccess, true);
      assert.deepEqual(listings, ['wf-1', 'wf-2']);
      assert.equal(baselineLocality, 'Whitefield');
      assert.equal(searchError, null);
      assert.equal(baselineError, 'Baseline timeout');
      assert.equal(isLoading, false);
    });
  });

  describe('Source wiring checks for MarketComparePage, OverviewPage, LoadingPipeline, and App.tsx', () => {
    it('wires pre-submit validation, input invalidation, retry button, and response bhk in MarketComparePage', () => {
      const source = fs.readFileSync(
        path.join(rootDir, 'src', 'pages', 'MarketComparePage.tsx'),
        'utf-8'
      );

      assert.match(source, /validateComparisonLocation\(/);
      assert.match(source, /validateMarketCompareSubmission\(/);
      assert.match(source, /invalidateComparisonForInputChange\(/);
      assert.match(source, /Retry Comparison/);
      assert.match(source, /comparisonData\.bhk == null \? 'All BHKs' : `\$\{comparisonData\.bhk\} BHK`/);
      assert.match(source, /handleLoadDemoComparison[\s\S]*?setMinArea\(''\)[\s\S]*?setMaxArea\(''\)/);
    });

    it('wires mutually exclusive loading/error/welcome/results states and partial baseline handling in Overview', () => {
      const overviewSource = fs.readFileSync(
        path.join(rootDir, 'src', 'pages', 'OverviewPage.tsx'),
        'utf-8'
      );
      const loadingSource = fs.readFileSync(
        path.join(rootDir, 'src', 'components', 'common', 'LoadingPipeline.tsx'),
        'utf-8'
      );
      const appSource = fs.readFileSync(
        path.join(rootDir, 'src', 'App.tsx'),
        'utf-8'
      );

      assert.match(overviewSource, /resolveOverviewViewState\(/);
      assert.match(overviewSource, /overviewViewState === 'loading'/);
      assert.match(overviewSource, /overviewViewState === 'welcome'/);
      assert.match(overviewSource, /Retry Baseline/);
      assert.match(loadingSource, /setCurrentStep\(0\)/);
      assert.match(loadingSource, /\[isSimulated,\s*onComplete,\s*location\]/);

      // App.tsx loadData must not overwrite baseline before searchListings completes
      const loadDataFn = appSource.slice(
        appSource.indexOf('const loadData ='),
        appSource.indexOf('const handleRetryBaseline =')
      );
      assert.equal(
        loadDataFn.indexOf('setBaseline(') > loadDataFn.indexOf('rentalService.searchListings'),
        true,
        'loadData must not clobber valid baseline before searchListings completes'
      );
      assert.match(appSource, /const handleRetryBaseline =/);
      assert.match(appSource, /baselineError=\{baselineError\}/);
    });
  });
});
