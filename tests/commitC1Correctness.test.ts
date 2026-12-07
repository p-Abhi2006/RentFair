import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import {
  isValidSavedListing,
  loadSavedListingsFromStorage,
  parseSavedListings,
  SAVED_LISTINGS_STORAGE_KEY,
} from '../src/utils/savedListings.ts';
import {
  createFeedbackPayload,
  formatFeedbackConfirmation,
  parseStoredFeedback,
  skipFeedbackDetails,
} from '../src/utils/feedback.ts';
import { formatInr } from '../src/utils/formatters.ts';
import { sortRentalListings } from '../src/utils/listingSort.ts';
import { MOCK_RENTAL_LISTINGS } from '../src/data/mockRentalData.ts';
import type { RentalListing } from '../src/types/rental.ts';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const rootDir = path.resolve(__dirname, '..');

function makeStorageMock(initial: Record<string, string> = {}) {
  const store = new Map<string, string>(Object.entries(initial));
  return {
    getItem(key: string): string | null {
      return store.has(key) ? store.get(key)! : null;
    },
    setItem(key: string, value: string): void {
      store.set(key, value);
    },
    store,
  };
}

function makeListing(overrides: Partial<RentalListing> & { id: string }): RentalListing {
  return {
    title: `Listing ${overrides.id}`,
    locality: 'Whitefield',
    rentAmount: 30000,
    depositAmount: 90000,
    bhk: 2,
    propertyType: 'APARTMENT',
    carpetAreaSqft: 1000,
    furnishing: 'SEMI_FURNISHED',
    bathrooms: 2,
    pricePerSqft: 30,
    fairnessScore: 80,
    fairnessCategory: 'FAIR',
    variancePercentage: 0,
    confidenceScore: 0.9,
    comparableCount: 10,
    features: [],
    sourcePlatform: 'NoBroker',
    scrapedAt: '2026-12-01T00:00:00Z',
    ...overrides,
  };
}

describe('Phase 2B Commit C1 — Frontend Correctness & Core UX Fixes', () => {
  describe('F-06: Saved listings localStorage sanitization & startup safety', () => {
    it('returns empty array for missing, blank, null, malformed JSON, objects, and primitives', () => {
      assert.deepEqual(parseSavedListings(null), []);
      assert.deepEqual(parseSavedListings(undefined), []);
      assert.deepEqual(parseSavedListings(''), []);
      assert.deepEqual(parseSavedListings('   '), []);
      assert.deepEqual(parseSavedListings('{malformed json'), []);
      assert.deepEqual(parseSavedListings('null'), []);
      assert.deepEqual(parseSavedListings('{}'), []);
      assert.deepEqual(parseSavedListings('{"id":"not-an-array"}'), []);
      assert.deepEqual(parseSavedListings('12345'), []);
      assert.deepEqual(parseSavedListings('true'), []);
      assert.deepEqual(parseSavedListings('"hello"'), []);

      const emptyStorage = makeStorageMock();
      assert.deepEqual(loadSavedListingsFromStorage(emptyStorage), []);

      const corruptedStorage = makeStorageMock({
        [SAVED_LISTINGS_STORAGE_KEY]: 'not-valid-json[[[',
      });
      assert.deepEqual(loadSavedListingsFromStorage(corruptedStorage), []);
    });

    it('filters invalid array elements while preserving valid listings and deduplicating IDs', () => {
      const validA = makeListing({ id: 'rf-saved-1', title: 'Sunlit 2 BHK' });
      const validB = makeListing({ id: 'rf-saved-2', title: 'Corner 3 BHK', rentAmount: 42000 });

      const mixedPayload = JSON.stringify([
        null,
        undefined,
        42,
        'string-entry',
        ['nested-array'],
        {},
        { id: '' },
        { id: '   ' },
        { id: 999 },
        validA,
        { ...validA, title: 'Duplicate ID should be skipped' },
        validB,
      ]);

      const parsed = parseSavedListings(mixedPayload);
      assert.equal(parsed.length, 2);
      assert.deepEqual(
        parsed.map((item) => item.id),
        ['rf-saved-1', 'rf-saved-2']
      );
      assert.equal(parsed[0].title, 'Sunlit 2 BHK');
      assert.equal(isValidSavedListing(validA), true);
      assert.equal(isValidSavedListing(null), false);
      assert.equal(isValidSavedListing(['rf-1']), false);
    });

    it('does not crash when storage throws and avoids startup overwrite even under StrictMode double effects', () => {
      const throwingStorage = {
        getItem() {
          throw new Error('SecurityError: storage blocked');
        },
      };
      assert.deepEqual(loadSavedListingsFromStorage(throwingStorage), []);

      // Simulate StrictMode double-effect invocation with explicit user-mutation ref semantics
      const storage = makeStorageMock({
        [SAVED_LISTINGS_STORAGE_KEY]: '{corrupted-preexisting-data',
      });
      const hasUserMutated = { current: false };
      const persistIfMutated = (items: RentalListing[]) => {
        if (!hasUserMutated.current) return;
        storage.setItem(SAVED_LISTINGS_STORAGE_KEY, JSON.stringify(items));
      };

      // StrictMode mount #1 & #2 must not touch existing storage
      persistIfMutated([]);
      persistIfMutated([]);
      assert.equal(storage.getItem(SAVED_LISTINGS_STORAGE_KEY), '{corrupted-preexisting-data');

      // Explicit user mutation enables persistence
      hasUserMutated.current = true;
      const savedItem = makeListing({ id: 'rf-user-saved-1' });
      persistIfMutated([savedItem]);
      assert.equal(parseSavedListings(storage.getItem(SAVED_LISTINGS_STORAGE_KEY)).length, 1);

      const appSource = fs.readFileSync(path.join(rootDir, 'src', 'App.tsx'), 'utf-8');
      assert.match(appSource, /loadSavedListingsFromStorage/);
      assert.doesNotMatch(appSource, /skipInitialSavedSyncRef/);
      assert.match(appSource, /hasUserMutatedSavedRef\s*=\s*React\.useRef<boolean>\(false\)/);
      assert.match(
        appSource,
        /useEffect\(\(\) => \{\s*if\s*\(!hasUserMutatedSavedRef\.current\)\s*\{\s*return;\s*\}/
      );
      assert.match(
        appSource,
        /handleToggleSave[\s\S]*?hasUserMutatedSavedRef\.current\s*=\s*true;/
      );
      assert.match(
        appSource,
        /handleClearSaved[\s\S]*?hasUserMutatedSavedRef\.current\s*=\s*true;/
      );
    });
  });

  describe('F-07: FeedbackWidget Skip behavior & persistence', () => {
    it('skipFeedbackDetails persists negative rating without calling Yes or showing Helpful', () => {
      const storage = makeStorageMock();
      const key = 'rentfair_feedback_test_skip';

      const payload = skipFeedbackDetails(storage, key);
      assert.equal(payload.rating, 'no');
      assert.equal(payload.type, 'demo_local_feedback');

      const stored = parseStoredFeedback(storage.getItem(key));
      assert.ok(stored);
      assert.equal(stored.rating, 'no');
      assert.equal(stored.categories, undefined);
      assert.equal(stored.comment, undefined);

      const confirmation = formatFeedbackConfirmation('no');
      assert.match(confirmation, /Feedback noted/);
      assert.doesNotMatch(confirmation, /Helpful/);
    });

    it('preserves Yes and full No feedback payloads and safely ignores invalid stored data', () => {
      const yesPayload = createFeedbackPayload('yes', { timestamp: '2026-12-07T10:00:00Z' });
      assert.equal(yesPayload.rating, 'yes');
      assert.match(formatFeedbackConfirmation('yes'), /\(Helpful\)/);

      const detailedNo = createFeedbackPayload('no', {
        categories: ['Market comparison'],
        comment: '  Need deposit context  ',
        timestamp: '2026-12-07T10:01:00Z',
      });
      assert.equal(detailedNo.rating, 'no');
      assert.equal(detailedNo.comment, 'Need deposit context');

      assert.equal(parseStoredFeedback('{broken'), null);
      assert.equal(parseStoredFeedback('{"rating":"maybe"}'), null);
    });

    it('FeedbackWidget wires Skip button to handleSkipDetails and never calls handleSelectYes', () => {
      const widgetSource = fs.readFileSync(
        path.join(rootDir, 'src', 'components', 'common', 'FeedbackWidget.tsx'),
        'utf-8'
      );

      assert.match(widgetSource, /const handleSkipDetails = \(\) =>/);
      assert.match(widgetSource, /onClick=\{handleSkipDetails\}/);

      const skipButtonMatch = widgetSource.match(/<button[\s\S]*?>\s*Skip\s*<\/button>/);
      assert.ok(skipButtonMatch, 'Skip button markup must be present');
      assert.doesNotMatch(skipButtonMatch[0], /handleSelectYes/);

      assert.match(widgetSource, /onClick=\{handleSelectYes\}/);
      assert.match(widgetSource, /onClick=\{handleSelectNo\}/);
    });
  });

  describe('F-17.1: Duplicate rupee symbol removal', () => {
    it('formatInr outputs a single rupee prefix and HousingBudgetPage has no duplicate literal ₹', () => {
      const formatted = formatInr(95000);
      assert.match(formatted, /^₹95,000$/);
      assert.equal((formatted.match(/₹/g) || []).length, 1);

      const budgetSource = fs.readFileSync(
        path.join(rootDir, 'src', 'pages', 'HousingBudgetPage.tsx'),
        'utf-8'
      );
      assert.doesNotMatch(budgetSource, /₹\s*\{formatInr\(/);
      assert.doesNotMatch(budgetSource, /₹\s*\{formatCurrency\(/);
    });
  });

  describe('F-17.2: Local Demo Mode sorting without exiting Demo Mode', () => {
    it('sorts listings by all five modes matching backend semantics and handles null/unassessed safely', () => {
      const zeroScore = makeListing({
        id: 'zero-score',
        rentAmount: 45000,
        carpetAreaSqft: 900,
        fairnessScore: 0,
        variancePercentage: 40,
      });
      const unassessed = makeListing({
        id: 'unassessed',
        rentAmount: null,
        carpetAreaSqft: null,
        fairnessScore: null,
        variancePercentage: null,
      });
      const fairMid = makeListing({
        id: 'fair-mid',
        rentAmount: 30000,
        carpetAreaSqft: 1400,
        fairnessScore: 78,
        variancePercentage: -8,
      });
      const highFairCheap = makeListing({
        id: 'best-deal',
        rentAmount: 24000,
        carpetAreaSqft: 1100,
        fairnessScore: 95,
        variancePercentage: -18,
      });

      const original = [zeroScore, unassessed, fairMid, highFairCheap];
      const snapshotIds = original.map((l) => l.id);

      assert.deepEqual(
        sortRentalListings(original, 'fairness').map((l) => l.id),
        ['best-deal', 'fair-mid', 'zero-score', 'unassessed']
      );
      assert.deepEqual(
        sortRentalListings(original, 'price_low').map((l) => l.id),
        ['best-deal', 'fair-mid', 'zero-score', 'unassessed']
      );
      assert.deepEqual(
        sortRentalListings(original, 'price_high').map((l) => l.id),
        ['zero-score', 'fair-mid', 'best-deal', 'unassessed']
      );
      assert.deepEqual(
        sortRentalListings(original, 'area_desc').map((l) => l.id),
        ['fair-mid', 'best-deal', 'zero-score', 'unassessed']
      );
      assert.deepEqual(
        sortRentalListings(original, 'variance_asc').map((l) => l.id),
        ['best-deal', 'fair-mid', 'zero-score', 'unassessed']
      );

      // Original array and listing objects remain unmutated
      assert.deepEqual(original.map((l) => l.id), snapshotIds);
    });

    it('sorts MOCK_RENTAL_LISTINGS cleanly across all modes and preserves all properties', () => {
      for (const mode of ['fairness', 'price_low', 'price_high', 'area_desc', 'variance_asc'] as const) {
        const sorted = sortRentalListings(MOCK_RENTAL_LISTINGS, mode);
        assert.equal(sorted.length, MOCK_RENTAL_LISTINGS.length);
        assert.equal(sorted.every((item) => item.isPlaceholder === true), true);
      }
    });

    it('ExploreRentalsPage and App.tsx keep Demo Mode active when sorting and keep live sorting intact', () => {
      const exploreSource = fs.readFileSync(
        path.join(rootDir, 'src', 'pages', 'ExploreRentalsPage.tsx'),
        'utf-8'
      );
      const appSource = fs.readFileSync(path.join(rootDir, 'src', 'App.tsx'), 'utf-8');

      assert.match(exploreSource, /if\s*\(isDemoMode\)\s*\{[\s\S]*?onDemoSort\?\.\(newSort\);[\s\S]*?return;[\s\S]*?\}/);
      assert.match(exploreSource, /useEffect\(\(\) => \{\s*setSortBy\(currentParams\.sortBy \|\| 'fairness'\);\s*\}, \[currentParams\.sortBy\]\)/);
      assert.match(appSource, /const handleDemoSort = \(sortBy: SearchFilterParams\['sortBy'\]\)/);
      assert.match(appSource, /onDemoSort=\{handleDemoSort\}/);
    });
  });

  describe('F-17.3: MarketComparePage manual execution & StrictMode safety', () => {
    it('does not invoke runComparison automatically on mount and exposes explicit run and sample actions', () => {
      const marketSource = fs.readFileSync(
        path.join(rootDir, 'src', 'pages', 'MarketComparePage.tsx'),
        'utf-8'
      );

      // No mount-time auto-execution effect calling runComparison()
      assert.doesNotMatch(
        marketSource,
        /useEffect\(\(\)\s*=>\s*\{[\s\S]*?runComparison\(\)[\s\S]*?\},\s*\[\s*\]\)/
      );

      // Re-entrancy protection against StrictMode / duplicate concurrent runs
      assert.match(marketSource, /isRequestInFlightRef/);
      assert.match(marketSource, /if\s*\(isRequestInFlightRef\.current\)\s*\{/);

      // Clear initial ready state with explicit live run and sample comparison buttons
      assert.match(marketSource, /!comparisonData && !isLoading && !error/);
      assert.match(marketSource, /onClick=\{runComparison\}/);
      assert.match(marketSource, /onClick=\{handleLoadDemoComparison\}/);
    });

    it('preserves sample provenance if a subsequent live comparison fails and flips to live only on success', () => {
      const marketSource = fs.readFileSync(
        path.join(rootDir, 'src', 'pages', 'MarketComparePage.tsx'),
        'utf-8'
      );

      // Extract runComparison body to verify provenance ordering
      const runStart = marketSource.indexOf('const runComparison = async () =>');
      const demoStart = marketSource.indexOf('const handleLoadDemoComparison = () =>');
      assert.ok(runStart >= 0 && demoStart > runStart, 'Expected runComparison before handleLoadDemoComparison');
      const runBody = marketSource.slice(runStart, demoStart);

      const awaitCallIdx = runBody.indexOf('await rentalService.compareMarkets(request)');
      const clearSampleIdx = runBody.indexOf('setIsSampleComparison(false)');
      const setDataIdx = runBody.indexOf('setComparisonData(response)');
      assert.ok(awaitCallIdx >= 0, 'Expected live API call inside runComparison');
      assert.ok(setDataIdx > awaitCallIdx, 'Response data must be installed after await succeeds');
      assert.ok(clearSampleIdx > awaitCallIdx, 'Sample provenance must only be cleared after live API call resolves');
    });
  });
});
