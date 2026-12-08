import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import {
  findInvalidOptionalPropertyField,
  findInvalidOptionalUserField,
  isOptionalNonNegativeFinite,
  isPositiveFinite,
  shouldScheduleSingleDebounce,
  validateComparisonInputs,
  validateSingleAffordabilityInputs,
} from '../src/utils/affordabilityState.ts';
import {
  createDebouncedTask,
  createRequestGuard,
  isAbortError,
} from '../src/utils/requestLifecycle.ts';
import type {
  PropertyFinancialProfile,
  UserFinancialContext,
} from '../src/types/finance.ts';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const rootDir = path.resolve(__dirname, '..');

const validProperty: PropertyFinancialProfile = {
  propertyId: 'prop-a',
  propertyTitle: '2 BHK Whitefield',
  locality: 'Whitefield',
  monthlyRent: 28000,
};

const validUser: UserFinancialContext = {
  monthlyIncome: 95000,
  nonHousingLivingExpenses: 35000,
  monthlySavingsTarget: 20000,
  currentSavings: 200000,
  customHousingRatioPercentage: 30,
};

describe('Phase 2C-B — Rental Affordability Stale Results & Validation', () => {
  describe('Runtime required & optional numeric validation helpers (affordabilityState.ts)', () => {
    it('validates required positive finite income and rent while rejecting <= 0, NaN, and Infinity', () => {
      assert.equal(isPositiveFinite(28000), true);
      assert.equal(isPositiveFinite(0), false);
      assert.equal(isPositiveFinite(-500), false);
      assert.equal(isPositiveFinite(Number.NaN), false);
      assert.equal(isPositiveFinite(Number.POSITIVE_INFINITY), false);

      assert.deepEqual(validateSingleAffordabilityInputs(validProperty, validUser), { valid: true });
      assert.deepEqual(
        validateComparisonInputs([validProperty, { ...validProperty, propertyId: 'prop-b' }], validUser),
        { valid: true }
      );

      const missingIncome = validateSingleAffordabilityInputs(validProperty, {
        ...validUser,
        monthlyIncome: 0,
      });
      assert.equal(missingIncome.valid, false);
      if (!missingIncome.valid) {
        assert.equal(missingIncome.reason, 'missing-income');
      }

      const invalidRent = validateSingleAffordabilityInputs(
        { ...validProperty, monthlyRent: Number.POSITIVE_INFINITY },
        validUser
      );
      assert.equal(invalidRent.valid, false);
      if (!invalidRent.valid) {
        assert.equal(invalidRent.reason, 'missing-rent');
      }

      const emptyProps = validateComparisonInputs([], validUser);
      assert.equal(emptyProps.valid, false);
      if (!emptyProps.valid) {
        assert.equal(emptyProps.reason, 'empty-properties');
      }
    });

    it('accepts undefined, null, 0, and finite positive values for all optional user & property fields', () => {
      assert.equal(isOptionalNonNegativeFinite(undefined), true);
      assert.equal(isOptionalNonNegativeFinite(null), true);
      assert.equal(isOptionalNonNegativeFinite(0), true);
      assert.equal(isOptionalNonNegativeFinite(4500.5), true);

      const minimalUser: UserFinancialContext = {
        monthlyIncome: 95000,
        nonHousingLivingExpenses: undefined,
        currentSavings: undefined,
        monthlySavingsTarget: undefined,
      };
      const zeroOptionalUser: UserFinancialContext = {
        monthlyIncome: 95000,
        nonHousingLivingExpenses: 0,
        currentSavings: 0,
        monthlySavingsTarget: 0,
      };
      const minimalProp: PropertyFinancialProfile = {
        ...validProperty,
        maintenanceCharges: undefined,
        utilityExpenses: undefined,
        commuteExpenses: undefined,
        otherHousingExpenses: undefined,
        securityDeposit: undefined,
        brokerageFee: undefined,
        movingAndSetupCosts: undefined,
      };
      const zeroOptionalProp: PropertyFinancialProfile = {
        ...validProperty,
        maintenanceCharges: 0,
        utilityExpenses: 0,
        commuteExpenses: 0,
        otherHousingExpenses: 0,
        securityDeposit: 0,
        brokerageFee: 0,
        movingAndSetupCosts: 0,
      };

      assert.equal(findInvalidOptionalUserField(minimalUser), null);
      assert.equal(findInvalidOptionalUserField(zeroOptionalUser), null);
      assert.equal(findInvalidOptionalPropertyField(minimalProp), null);
      assert.equal(findInvalidOptionalPropertyField(zeroOptionalProp), null);
      assert.deepEqual(validateSingleAffordabilityInputs(minimalProp, minimalUser), { valid: true });
      assert.deepEqual(validateComparisonInputs([minimalProp, zeroOptionalProp], zeroOptionalUser), {
        valid: true,
      });
    });

    it('rejects negative, NaN, Infinity, and -Infinity across every optional user & property field in single and comparison flows', () => {
      const invalidValues = [-1, -500.25, Number.NaN, Number.POSITIVE_INFINITY, Number.NEGATIVE_INFINITY];
      const optionalUserKeys: Array<keyof UserFinancialContext> = [
        'nonHousingLivingExpenses',
        'currentSavings',
        'monthlySavingsTarget',
      ];
      const optionalPropKeys: Array<keyof PropertyFinancialProfile> = [
        'maintenanceCharges',
        'utilityExpenses',
        'commuteExpenses',
        'otherHousingExpenses',
        'securityDeposit',
        'brokerageFee',
        'movingAndSetupCosts',
      ];

      for (const badVal of invalidValues) {
        assert.equal(isOptionalNonNegativeFinite(badVal), false);

        for (const key of optionalUserKeys) {
          const badUser = { ...validUser, [key]: badVal };
          assert.ok(findInvalidOptionalUserField(badUser) !== null);
          const singleRes = validateSingleAffordabilityInputs(validProperty, badUser);
          assert.equal(singleRes.valid, false);
          if (!singleRes.valid) {
            assert.equal(singleRes.reason, 'invalid-optional');
          }
          const compRes = validateComparisonInputs([validProperty], badUser);
          assert.equal(compRes.valid, false);
          if (!compRes.valid) {
            assert.equal(compRes.reason, 'invalid-optional');
          }
        }

        for (const key of optionalPropKeys) {
          const badProp = { ...validProperty, [key]: badVal };
          assert.ok(findInvalidOptionalPropertyField(badProp) !== null);
          const singleRes = validateSingleAffordabilityInputs(badProp, validUser);
          assert.equal(singleRes.valid, false);
          if (!singleRes.valid) {
            assert.equal(singleRes.reason, 'invalid-optional');
          }
          const compRes = validateComparisonInputs([validProperty, badProp], validUser);
          assert.equal(compRes.valid, false);
          if (!compRes.valid) {
            assert.equal(compRes.reason, 'invalid-optional');
          }
        }
      }
    });

    it('gates debounced profile recalculation strictly on valid optional fields, active mode, and evaluation flag', () => {
      assert.equal(
        shouldScheduleSingleDebounce({
          activeMode: 'single',
          hasSingleEvaluation: true,
          propertyRent: 28000,
          userProfile: validUser,
        }),
        true
      );
      assert.equal(
        shouldScheduleSingleDebounce({
          activeMode: 'compare',
          hasSingleEvaluation: true,
          propertyRent: 28000,
          userProfile: validUser,
        }),
        false
      );
      assert.equal(
        shouldScheduleSingleDebounce({
          activeMode: 'single',
          hasSingleEvaluation: false,
          propertyRent: 28000,
          userProfile: validUser,
        }),
        false
      );
      assert.equal(
        shouldScheduleSingleDebounce({
          activeMode: 'single',
          hasSingleEvaluation: true,
          propertyRent: 28000,
          userProfile: { ...validUser, nonHousingLivingExpenses: -100 },
        }),
        false
      );
      assert.equal(
        shouldScheduleSingleDebounce({
          activeMode: 'single',
          hasSingleEvaluation: true,
          propertyRent: 28000,
          userProfile: { ...validUser, currentSavings: Number.POSITIVE_INFINITY },
        }),
        false
      );
    });
  });

  describe('Runtime async request guard & debounce cancellation simulations', () => {
    it('immediately clears stale singleResult on profile edit, coalesces rapid keystrokes, and cancels on mode switch to compare', async () => {
      const singleGuard = createRequestGuard();
      let activeMode: 'single' | 'compare' = 'single';
      let singleResult: string | null = 'initial-result-for-95000';
      let autoRecalculateSingle = true;
      let singleError: string | null = null;
      const evaluatedIncomes: number[] = [];

      const debounced = createDebouncedTask((user: UserFinancialContext) => {
        const check = validateSingleAffordabilityInputs(validProperty, user);
        if (!check.valid) return;
        const handle = singleGuard.begin();
        evaluatedIncomes.push(user.monthlyIncome);
        if (singleGuard.isCurrent(handle.seq)) {
          singleResult = `result-for-${user.monthlyIncome}`;
        }
      }, 25);

      const simulateProfileEdit = (user: UserFinancialContext) => {
        const invalidOpt = findInvalidOptionalUserField(user);
        if (invalidOpt) {
          debounced.cancel();
          singleGuard.cancel();
          singleResult = null;
          singleError = invalidOpt;
          return;
        }
        if (
          shouldScheduleSingleDebounce({
            activeMode,
            hasSingleEvaluation: singleResult !== null || autoRecalculateSingle,
            propertyRent: validProperty.monthlyRent,
            userProfile: user,
          })
        ) {
          singleResult = null;
          singleError = null;
          debounced.schedule(user);
        } else {
          debounced.cancel();
        }
      };

      // Invalid optional field never reaches debounce scheduling
      simulateProfileEdit({ ...validUser, nonHousingLivingExpenses: -50 });
      assert.equal(singleResult, null);
      assert.equal(debounced.isPending(), false);
      assert.match(singleError || '', /Living expenses/);

      // Rapid valid keystrokes clear stale singleResult immediately and only run latest
      singleResult = 'initial-result-for-95000';
      simulateProfileEdit({ ...validUser, monthlyIncome: 70000 });
      assert.equal(singleResult, null, 'Stale result must clear immediately on first keystroke');
      simulateProfileEdit({ ...validUser, monthlyIncome: 82000 });
      assert.equal(singleResult, null);
      await new Promise((r) => setTimeout(r, 45));
      assert.deepEqual(evaluatedIncomes, [82000]);
      assert.equal(singleResult, 'result-for-82000');

      // Edit profile, then switch to compare before 300ms -> pending debounce cancelled cleanly
      simulateProfileEdit({ ...validUser, monthlyIncome: 65000 });
      assert.equal(singleResult, null);
      assert.equal(debounced.isPending(), true);

      activeMode = 'compare';
      if (debounced.isPending()) {
        debounced.cancel();
        autoRecalculateSingle = false;
      }
      assert.equal(debounced.isPending(), false);
      await new Promise((r) => setTimeout(r, 45));
      assert.deepEqual(evaluatedIncomes, [82000], 'No background evaluation may run after switching to compare');

      // Returning to single preserves clean null state and does not auto-trigger
      activeMode = 'single';
      assert.equal(singleResult, null);
      assert.deepEqual(evaluatedIncomes, [82000]);
    });

    it('prevents an older in-flight comparison from overwriting a newer run or edited/removed inputs', async () => {
      const comparisonGuard = createRequestGuard();
      let comparisonResult: string | null = 'old-result';
      let isEvaluating = false;

      let resolveOlder!: (v: string) => void;
      const olderPromise = new Promise<string>((r) => {
        resolveOlder = r;
      });
      const req1 = comparisonGuard.begin();
      isEvaluating = true;
      const olderTask = olderPromise.then((res) => {
        if (!req1.signal.aborted && comparisonGuard.isCurrent(req1.seq)) {
          comparisonResult = res;
        }
      });

      comparisonGuard.cancel();
      isEvaluating = false;
      comparisonResult = null;

      let resolveNewer!: (v: string) => void;
      const newerPromise = new Promise<string>((r) => {
        resolveNewer = r;
      });
      const req2 = comparisonGuard.begin();
      isEvaluating = true;
      const newerTask = newerPromise.then((res) => {
        if (!req2.signal.aborted && comparisonGuard.isCurrent(req2.seq)) {
          comparisonResult = res;
          isEvaluating = false;
        }
      });

      resolveNewer('newer-comparison-result');
      await newerTask;
      assert.equal(comparisonResult, 'newer-comparison-result');
      assert.equal(isEvaluating, false);

      resolveOlder('stale-older-result');
      await olderTask;

      assert.equal(req1.signal.aborted, true);
      assert.equal(comparisonResult, 'newer-comparison-result');
    });

    it('clears previous singleResult when invalid input or API failure occurs on new inspection', async () => {
      const singleGuard = createRequestGuard();
      let singleResult: string | null = 'property-A-result';
      let isEvaluating = false;
      let singleError: string | null = null;

      const invalidCheck = validateSingleAffordabilityInputs(
        { ...validProperty, monthlyRent: 0 },
        validUser
      );
      if (!invalidCheck.valid) {
        singleGuard.cancel();
        isEvaluating = false;
        singleResult = null;
        singleError = invalidCheck.message;
      }
      assert.equal(singleResult, null);
      assert.equal(isEvaluating, false);
      assert.equal(singleError, 'Please specify a monthly rent greater than zero.');

      singleResult = 'property-A-result';
      const reqB = singleGuard.begin();
      isEvaluating = true;
      singleResult = null;
      singleError = null;

      try {
        await Promise.reject(new Error('Affordability service unavailable'));
        if (!reqB.signal.aborted && singleGuard.isCurrent(reqB.seq)) {
          singleResult = 'property-B-result';
        }
      } catch (err) {
        if (!isAbortError(err) && singleGuard.isCurrent(reqB.seq)) {
          singleResult = null;
          singleError = (err as Error).message;
        }
      } finally {
        if (singleGuard.isCurrent(reqB.seq)) {
          isEvaluating = false;
        }
      }

      assert.equal(singleResult, null);
      assert.equal(isEvaluating, false);
      assert.equal(singleError, 'Affordability service unavailable');
    });
  });

  describe('RentalAffordabilityPage source-inspection wiring checks', () => {
    it('wires immediate singleResult clearing on profile edit, optional validation, and mode-switch cancellation', () => {
      const source = fs.readFileSync(
        path.join(rootDir, 'src', 'pages', 'RentalAffordabilityPage.tsx'),
        'utf-8'
      );

      assert.equal(source.match(/useEffect\(/g)?.length, 1);
      assert.match(source, /autoRecalculateSingleRef/);

      const selectModeFn = source.slice(
        source.indexOf('const handleSelectMode ='),
        source.indexOf('const handleProfileFieldChange =')
      );
      assert.match(selectModeFn, /mode === 'compare'/);
      assert.match(selectModeFn, /singleEvaluateDebounceRef\.current\.isPending\(\)/);
      assert.match(selectModeFn, /singleEvaluateDebounceRef\.current\.cancel\(\)/);
      assert.match(selectModeFn, /autoRecalculateSingleRef\.current = false/);

      const profileFn = source.slice(
        source.indexOf('const handleProfileFieldChange ='),
        source.indexOf('const updateSinglePropertyField =')
      );
      assert.match(profileFn, /invalidateComparisonState\(\)/);
      assert.match(profileFn, /findInvalidOptionalUserField\(updated\)/);
      assert.match(profileFn, /invalidateSingleState\(true,\s*false\)/);
      assert.match(profileFn, /scheduleDebouncedSingleEvaluation\(singleProperty,\s*updated\)/);
    });

    it('wires comparison invalidation and clears stale singleResult across edit, validation, and failure paths', () => {
      const source = fs.readFileSync(
        path.join(rootDir, 'src', 'pages', 'RentalAffordabilityPage.tsx'),
        'utf-8'
      );

      for (const fnName of [
        'handleLoadDemoProfile',
        'handleAddComparisonProperty',
        'handleRemoveComparisonProperty',
        'handleComparisonPropertyChange',
      ]) {
        assert.ok(
          source.includes(fnName),
          `Expected handler ${fnName}`
        );
      }

      const evalSingleFn = source.slice(
        source.indexOf('const handleEvaluateSingle ='),
        source.indexOf('const handleRunComparison =')
      );
      assert.match(evalSingleFn, /validateSingleAffordabilityInputs\(prop, user\)/);
      assert.match(evalSingleFn, /invalidateSingleState\(false\)/);
      assert.match(evalSingleFn, /autoRecalculateSingleRef\.current = true/);
      assert.match(evalSingleFn, /setSingleResult\(null\)/);
    });
  });
});
