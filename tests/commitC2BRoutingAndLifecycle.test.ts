import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import {
  VALID_NAV_TABS,
  buildTabPath,
  resolveTabFromLocation,
} from '../src/utils/routing.ts';
import {
  createDebouncedTask,
  createRequestGuard,
  isAbortError,
} from '../src/utils/requestLifecycle.ts';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const rootDir = path.resolve(__dirname, '..');

describe('Phase 2B Commit C2B — Routing & Request Lifecycle Reliability', () => {
  describe('F-17.6: Clean-path & hash-compatible routing helper', () => {
    it('resolves root "/" and empty inputs to overview', () => {
      assert.equal(resolveTabFromLocation('/', ''), 'overview');
      assert.equal(resolveTabFromLocation('', ''), 'overview');
      assert.equal(resolveTabFromLocation('///', ''), 'overview');
    });

    it('resolves every supported clean pathname (including trailing slashes)', () => {
      for (const tab of VALID_NAV_TABS) {
        assert.equal(resolveTabFromLocation(`/${tab}`, ''), tab);
        assert.equal(resolveTabFromLocation(`/${tab}/`, ''), tab);
        assert.equal(resolveTabFromLocation(buildTabPath(tab), ''), tab);
      }
      assert.equal(buildTabPath('overview'), '/');
      assert.equal(buildTabPath('market-compare'), '/market-compare');
    });

    it('gives valid explicit hash routes precedence over pathname for backward compatibility', () => {
      assert.equal(resolveTabFromLocation('/explore', '#advisor'), 'advisor');
      assert.equal(resolveTabFromLocation('/budget', '#/market-compare'), 'market-compare');
      assert.equal(resolveTabFromLocation('/explore', '#overview'), 'overview');
      assert.equal(resolveTabFromLocation('/', '#saved'), 'saved');
      assert.equal(resolveTabFromLocation('/', '#/affordability'), 'affordability');
    });

    it('falls back to valid pathname when hash is invalid, and falls back to overview when both are unknown', () => {
      assert.equal(resolveTabFromLocation('/market-compare', '#unknown-section'), 'market-compare');
      assert.equal(resolveTabFromLocation('/insights', '#'), 'insights');
      assert.equal(resolveTabFromLocation('/nonexistent-route', ''), 'overview');
      assert.equal(resolveTabFromLocation('/explore/nested/unknown', ''), 'overview');
      assert.equal(resolveTabFromLocation('/nonexistent', '#still-unknown'), 'overview');
    });

    it('wires clean-path routing, hashchange, popstate, and duplicate-history prevention in App.tsx', () => {
      const appSource = fs.readFileSync(path.join(rootDir, 'src', 'App.tsx'), 'utf-8');
      assert.match(appSource, /resolveTabFromLocation\(window\.location\.pathname,\s*window\.location\.hash\)/);
      assert.match(appSource, /buildTabPath\(tab\)/);
      assert.match(appSource, /addEventListener\('hashchange'/);
      assert.match(appSource, /addEventListener\('popstate'/);
      assert.match(appSource, /window\.history\.pushState/);
      assert.match(appSource, /window\.history\.replaceState/);
      assert.match(appSource, /if\s*\(resolvedCurrent !== tab\)/);
    });
  });

  describe('F-17.5: RequestGuard, DebouncedTask & AbortError utilities', () => {
    it('aborts superseded requests and invalidates stale sequences', () => {
      const guard = createRequestGuard();
      const first = guard.begin();
      assert.equal(first.signal.aborted, false);
      assert.equal(guard.isCurrent(first.seq), true);

      const second = guard.begin();
      assert.equal(first.signal.aborted, true, 'First request signal must abort when superseded');
      assert.equal(guard.isCurrent(first.seq), false, 'Superseded sequence must no longer be current');
      assert.equal(second.signal.aborted, false);
      assert.equal(guard.isCurrent(second.seq), true);

      guard.cancel();
      assert.equal(second.signal.aborted, true, 'Cancel/unmount must abort active signal');
      assert.equal(guard.isCurrent(second.seq), false, 'Cancel/unmount must invalidate current seq');
    });

    it('coalesces rapid debounced invocations and cancels pending execution deterministically', async () => {
      const calls: number[] = [];
      const debounced = createDebouncedTask((n: number) => {
        calls.push(n);
      }, 30);

      debounced.schedule(1);
      debounced.schedule(2);
      debounced.schedule(3);
      assert.equal(debounced.isPending(), true);

      await new Promise((resolve) => setTimeout(resolve, 60));
      assert.deepEqual(calls, [3]);
      assert.equal(debounced.isPending(), false);

      debounced.schedule(99);
      assert.equal(debounced.isPending(), true);
      debounced.cancel();
      assert.equal(debounced.isPending(), false);

      await new Promise((resolve) => setTimeout(resolve, 60));
      assert.deepEqual(calls, [3], 'Cancelled debounced call must never fire');
    });

    it('distinguishes AbortError from non-abort errors cleanly', () => {
      assert.equal(isAbortError(new DOMException('Aborted', 'AbortError')), true);
      assert.equal(isAbortError({ name: 'AbortError' }), true);
      assert.equal(isAbortError(new TypeError('Failed to fetch')), false);
      assert.equal(isAbortError(null), false);
    });
  });

  describe('F-17.5: Component cancellation, unmount, and timer-cleanup wiring', () => {
    it('App.tsx cleans up search requests and toast timeout on unmount and demo/live switches', () => {
      const appSource = fs.readFileSync(path.join(rootDir, 'src', 'App.tsx'), 'utf-8');
      assert.match(appSource, /toastTimeoutRef/);
      assert.match(appSource, /clearTimeout\(toastTimeoutRef\.current\)/);
      assert.match(appSource, /abortController\.signal\.aborted \|\| currentSeq !== searchSeqRef\.current/);
      assert.match(appSource, /if \(isAbortError\(err\) \|\| currentSeq !== searchSeqRef\.current\)/);
      const demoFn = appSource.slice(
        appSource.indexOf('const handleUseDemoData ='),
        appSource.indexOf('const handleDemoSort =')
      );
      assert.match(demoFn, /abortControllerRef\.current\?\.abort\(\)/);
      assert.match(demoFn, /searchSeqRef\.current \+= 1/);
    });

    it('RentalAffordabilityPage preserves exact single useEffect invariant and adds debounced + cancelled requests', () => {
      const source = fs.readFileSync(
        path.join(rootDir, 'src', 'pages', 'RentalAffordabilityPage.tsx'),
        'utf-8'
      );
      const useEffectMatches = source.match(/useEffect\(/g);
      assert.equal(useEffectMatches?.length, 1);
      assert.match(source, /useUnmountCleanup/);
      assert.match(source, /singleGuardRef/);
      assert.match(source, /comparisonGuardRef/);
      assert.match(source, /createDebouncedTask\([\s\S]*?300\)/);
      assert.match(source, /scheduleDebouncedSingleEvaluation/);
      assert.match(source, /handleProfileFieldChange/);
      assert.match(source, /updateSinglePropertyField/);
      assert.match(source, /comparePropertiesAffordability\(\s*\{[\s\S]*?properties:\s*DEMO_COMPARISON_PROPERTIES[\s\S]*?\},\s*\{\s*signal\s*\}/);
      assert.match(source, /evaluateAffordability\(\s*\{[\s\S]*?\},\s*\{\s*signal\s*\}/);

      const runComparisonFn = source.slice(
        source.indexOf('const handleRunComparison ='),
        source.indexOf('const handleAddComparisonProperty =')
      );
      assert.match(runComparisonFn, /comparisonGuardRef\.current\.cancel\(\)/);
      assert.match(runComparisonFn, /setIsEvaluatingComparison\(false\)/);
      const failMatches = runComparisonFn.match(/failComparisonValidation\(/g);
      assert.equal(failMatches?.length, 3, 'All three validation branches must call failComparisonValidation');

      const removeComparisonFn = source.slice(
        source.indexOf('const handleRemoveComparisonProperty ='),
        source.indexOf('const handleComparisonPropertyChange =')
      );
      assert.match(removeComparisonFn, /comparisonGuardRef\.current\.cancel\(\)/);
      assert.match(removeComparisonFn, /setIsEvaluatingComparison\(false\)/);
      assert.match(removeComparisonFn, /setComparisonResult\(null\)/);
    });

    it('HousingBudgetPage adds AbortController, stale suppression, validation cancellation, clear-form cancellation, and unmount cleanup', () => {
      const source = fs.readFileSync(
        path.join(rootDir, 'src', 'pages', 'HousingBudgetPage.tsx'),
        'utf-8'
      );
      assert.match(source, /requestGuardRef/);
      assert.match(source, /useUnmountCleanup/);
      assert.match(source, /financeService\.calculateBudget\(payload,\s*\{\s*signal\s*\}\)/);
      assert.match(source, /if \(isAbortError\(err\) \|\| !requestGuardRef\.current\.isCurrent\(seq\)\)/);
      const clearFn = source.slice(
        source.indexOf('const handleClearForm ='),
        source.indexOf('const handleCalculate =')
      );
      assert.match(clearFn, /requestGuardRef\.current\.cancel\(\)/);
      const calcFn = source.slice(
        source.indexOf('const handleCalculate ='),
        source.indexOf('const handleApplyToExplore =')
      );
      const invalidGuardSlice = calcFn.slice(0, calcFn.indexOf('requestGuardRef.current.begin()'));
      assert.match(invalidGuardSlice, /requestGuardRef\.current\.cancel\(\)/);
      assert.match(invalidGuardSlice, /setIsCalculating\(false\)/);
    });

    it('AiAdvisorPage cancels custom stress requests on supersede, invalidation, reload, and unmount', () => {
      const source = fs.readFileSync(
        path.join(rootDir, 'src', 'pages', 'AiAdvisorPage.tsx'),
        'utf-8'
      );
      assert.match(source, /customStressGuardRef/);
      const invalidateFn = source.slice(
        source.indexOf('const invalidateAnalysis ='),
        source.indexOf('useEffect(() => {')
      );
      assert.match(invalidateFn, /customStressGuardRef\.current\.cancel\(\)/);
      const rerunFn = source.slice(
        source.indexOf('const handleRerunCustomStress ='),
        source.indexOf('const handleRefineDiagnosis =')
      );
      assert.match(rerunFn, /customStressGuardRef\.current\.begin\(\)/);
      assert.match(rerunFn, /\{\s*signal\s*\}/);
      assert.match(rerunFn, /isAbortError\(err\)/);
    });

    it('MarketComparePage cancels live requests cleanly, lets demo supersede live, and cleans up duplicateNotice timer', () => {
      const source = fs.readFileSync(
        path.join(rootDir, 'src', 'pages', 'MarketComparePage.tsx'),
        'utf-8'
      );
      assert.match(source, /comparisonGuardRef/);
      assert.match(source, /duplicateNoticeTimeoutRef/);
      assert.match(source, /clearDuplicateNoticeTimeout/);
      assert.match(source, /compareMarkets\(request,\s*\{\s*signal\s*\}\)/);
      const demoFn = source.slice(
        source.indexOf('const handleLoadDemoComparison ='),
        source.indexOf('// Format timestamp helper')
      );
      assert.match(demoFn, /comparisonGuardRef\.current\.cancel\(\)/);
      assert.match(demoFn, /isRequestInFlightRef\.current = false/);
    });
  });

  describe('F-17.5 Regression: In-flight validation cancellation & stale-debounce invalidation', () => {
    it('prevents a stale comparison or housing request from overwriting state after validation failure', async () => {
      const guard = createRequestGuard();
      let isLoading = false;
      let result: string | null = null;
      let error: string | null = null;

      let resolveSlowRequest!: (value: string) => void;
      const slowPromise = new Promise<string>((resolve) => {
        resolveSlowRequest = resolve;
      });

      const inFlight = guard.begin();
      isLoading = true;
      const pending = slowPromise.then((value) => {
        if (!inFlight.signal.aborted && guard.isCurrent(inFlight.seq)) {
          result = value;
          isLoading = false;
        }
      });

      // Validation fails while slow request is still in flight
      guard.cancel();
      isLoading = false;
      error = 'Please specify a valid monthly income greater than zero.';

      resolveSlowRequest('stale-server-result');
      await pending;

      assert.equal(inFlight.signal.aborted, true);
      assert.equal(isLoading, false);
      assert.equal(result, null, 'Cancelled request must not commit stale result');
      assert.equal(error, 'Please specify a valid monthly income greater than zero.');
    });

    it('cancels pending debounced snapshot and active single request when monthlyRent changes or monthlyIncome becomes invalid', async () => {
      const guard = createRequestGuard();
      const firedSnapshots: Array<{ rent: number; income: number }> = [];
      let activeLoading = false;

      const debounced = createDebouncedTask((rent: number, income: number) => {
        const handle = guard.begin();
        activeLoading = true;
        firedSnapshots.push({ rent, income });
        void handle;
      }, 25);

      // Pending debounce from profile drawer edit at rent = 28000
      debounced.schedule(28000, 95000);
      assert.equal(debounced.isPending(), true);

      // Property rent changes before timer fires -> stale debounce cancelled
      debounced.cancel();
      assert.equal(debounced.isPending(), false);
      await new Promise((resolve) => setTimeout(resolve, 45));
      assert.deepEqual(firedSnapshots, [], 'Outdated rent snapshot must never execute');

      // New evaluation starts, then monthlyIncome is cleared (<= 0) while debounced edit is pending
      const activeReq = guard.begin();
      activeLoading = true;
      debounced.schedule(35000, 105000);

      // Clearing income cancels both pending debounce and active single request
      debounced.cancel();
      guard.cancel();
      activeLoading = false;

      await new Promise((resolve) => setTimeout(resolve, 45));
      assert.equal(activeReq.signal.aborted, true);
      assert.equal(guard.isCurrent(activeReq.seq), false);
      assert.equal(activeLoading, false);
      assert.deepEqual(firedSnapshots, []);
    });
  });
});
