import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import { resolveBudgetToSearchPlan } from '../src/utils/budgetNavigation.ts';
import { MOCK_RENTAL_LISTINGS } from '../src/data/mockRentalData.ts';
import type { SearchFilterParams } from '../src/types/rental.ts';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const rootDir = path.resolve(__dirname, '..');

const baseSearchParams: SearchFilterParams = {
  location: '',
  bhk: '2',
  propertyType: 'all',
  maxRent: 80000,
  furnishing: 'all',
  sortBy: 'fairness',
};

describe('Phase 2C-A — Search Error Recovery & Budget-to-Search Navigation', () => {
  describe('resolveBudgetToSearchPlan runtime behavior', () => {
    it('does not schedule live search or emit success toast when locality is empty', () => {
      for (const emptyLoc of ['', '   ', '\t']) {
        const plan = resolveBudgetToSearchPlan({
          maxRent: 28500,
          isDemoMode: false,
          searchParams: { ...baseSearchParams, location: emptyLoc },
          demoListings: MOCK_RENTAL_LISTINGS,
        });

        assert.equal(plan.mode, 'empty-location');
        assert.equal(plan.updatedParams.maxRent, 28500);
        assert.equal(plan.toast.type, 'info');
        assert.doesNotMatch(plan.toast.message, /filtered to maximum budget/i);
        assert.match(plan.toast.message, /Enter a locality/i);
      }
    });

    it('keeps Demo Mode active without triggering live search and filters demo listings within budget', () => {
      const plan = resolveBudgetToSearchPlan({
        maxRent: 28500,
        isDemoMode: true,
        searchParams: {
          ...baseSearchParams,
          location: 'Whitefield, Bangalore',
          sortBy: 'price_low',
        },
        demoListings: MOCK_RENTAL_LISTINGS,
      });

      assert.equal(plan.mode, 'demo');
      assert.equal(plan.updatedParams.maxRent, 28500);
      assert.ok(plan.filteredListings.length > 0);
      assert.ok(
        plan.filteredListings.every((l) => l.rentAmount != null && l.rentAmount <= 28500),
        'All filtered demo listings must satisfy <= maxRent'
      );
      for (let i = 1; i < plan.filteredListings.length; i += 1) {
        assert.ok(
          (plan.filteredListings[i - 1].rentAmount ?? 0) <= (plan.filteredListings[i].rentAmount ?? 0),
          'Demo listings must respect active sortBy order'
        );
      }
      assert.equal(plan.toast.type, 'success');
      assert.match(plan.toast.message, /Demo Mode/i);
    });

    it('emits neutral info toast when no Demo Mode listings fit the budget cap', () => {
      const plan = resolveBudgetToSearchPlan({
        maxRent: 5000,
        isDemoMode: true,
        searchParams: { ...baseSearchParams, location: 'Whitefield, Bangalore' },
        demoListings: MOCK_RENTAL_LISTINGS,
      });

      assert.equal(plan.mode, 'demo');
      assert.equal(plan.filteredListings.length, 0);
      assert.equal(plan.toast.type, 'info');
      assert.match(plan.toast.message, /No Demo Mode properties match/i);
    });

    it('returns live search plan only when not in Demo Mode and locality is populated', () => {
      const plan = resolveBudgetToSearchPlan({
        maxRent: 42000.4,
        isDemoMode: false,
        searchParams: { ...baseSearchParams, location: 'Indiranagar, Bangalore' },
        demoListings: MOCK_RENTAL_LISTINGS,
      });

      assert.equal(plan.mode, 'live');
      assert.equal(plan.updatedParams.maxRent, 42000);
      assert.equal(plan.updatedParams.location, 'Indiranagar, Bangalore');
      assert.match(plan.successMessage, /42,000\/mo/);
    });
  });

  describe('UI error recovery, SearchPanel retention, and App toast ordering integration', () => {
    it('keeps OverviewPage and ExploreRentalsPage mounted on search failure with SearchPanel inputs intact', () => {
      const appSource = fs.readFileSync(path.join(rootDir, 'src', 'App.tsx'), 'utf-8');
      const overviewSource = fs.readFileSync(path.join(rootDir, 'src', 'pages', 'OverviewPage.tsx'), 'utf-8');
      const exploreSource = fs.readFileSync(path.join(rootDir, 'src', 'pages', 'ExploreRentalsPage.tsx'), 'utf-8');
      const errorStateSource = fs.readFileSync(path.join(rootDir, 'src', 'components', 'common', 'ErrorState.tsx'), 'utf-8');
      const searchPanelSource = fs.readFileSync(path.join(rootDir, 'src', 'components', 'search', 'SearchPanel.tsx'), 'utf-8');

      // App.tsx no longer unmounts OverviewPage or ExploreRentalsPage behind `error && !isDemoMode`
      assert.doesNotMatch(
        appSource,
        /currentTab === '(?:overview|explore)' && \(\s*error && !isDemoMode \?/
      );
      assert.match(appSource, /searchError=\{error\}/);
      assert.match(appSource, /onDismissError=\{handleDismissSearchError\}/);
      assert.match(appSource, /currentParams=\{searchParams\}/);

      // OverviewPage keeps SearchPanel mounted above recoverable ErrorState and avoids stale 0-baseline behind errors
      assert.match(overviewSource, /currentParams \|\| \{/);
      assert.match(overviewSource, /!isSearching && searchError && !isDemoMode \?/);
      assert.match(overviewSource, /onDismiss=\{onDismissError\}/);

      // ExploreRentalsPage keeps SearchPanel mounted above recoverable ErrorState without rendering conflicting EmptyState
      assert.match(exploreSource, /!isSearching && searchError && !isDemoMode \?/);
      assert.match(exploreSource, /onDismiss=\{onDismissError\}/);

      // ErrorState supports explicit dismissal back to search
      assert.match(errorStateSource, /onDismiss\?: \(\) => void/);
      assert.match(errorStateSource, /dismissLabel = 'Back to Search'/);

      // SearchPanel slider handles budget caps below 10k or above 150k without desync
      assert.match(searchPanelSource, /Math\.min\(10000,\s*maxRent\)/);
      assert.match(searchPanelSource, /Math\.max\(150000,\s*maxRent\)/);
    });

    it('gates success toast strictly on awaited live search completion and prevents optimistic success in App.tsx', () => {
      const appSource = fs.readFileSync(path.join(rootDir, 'src', 'App.tsx'), 'utf-8');
      assert.match(appSource, /const loadData = async \(params: Partial<SearchFilterParams> = \{\}\): Promise<boolean>/);

      const budgetFn = appSource.slice(
        appSource.indexOf('const handleApplyBudgetToSearch ='),
        appSource.indexOf('const handleUseDemoData =')
      );
      assert.match(budgetFn, /if \(plan\.mode === 'demo'\)/);
      assert.match(budgetFn, /if \(plan\.mode === 'empty-location'\)/);
      assert.match(budgetFn, /const succeeded = await loadData\(plan\.updatedParams\)/);
      assert.match(budgetFn, /if \(succeeded\) \{\s*showToast\(plan\.successMessage,\s*'success'\);\s*\}/);

      // Empty-location branch returns before calling loadData
      assert.ok(
        budgetFn.indexOf("plan.mode === 'empty-location'") < budgetFn.indexOf('await loadData'),
        'Empty-locality path must return without calling loadData'
      );
    });
  });
});
