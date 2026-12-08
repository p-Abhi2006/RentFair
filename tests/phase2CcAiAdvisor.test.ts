import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import {
  buildAdvisorContextFingerprint,
  DEFAULT_CUSTOM_STRESS_PARAMS,
  hasValidPropertyRent,
  hasValidUserIncome,
  isAdvisoryReady,
  validateAdvisoryInputs,
  type CustomStressParams,
} from '../src/utils/advisorState.ts';
import { createRequestGuard, isAbortError } from '../src/utils/requestLifecycle.ts';
import type { PropertyFinancialProfile, UserFinancialContext } from '../src/types/finance.ts';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const rootDir = path.resolve(__dirname, '..');

const baseProperty: PropertyFinancialProfile = {
  propertyId: 'prop-1',
  propertyTitle: '2 BHK Indiranagar',
  locality: 'Indiranagar',
  monthlyRent: 35000,
  maintenanceCharges: 3000,
  utilityExpenses: 2500,
  commuteExpenses: 1500,
  otherHousingExpenses: 500,
  securityDeposit: 105000,
  brokerageFee: 0,
  movingAndSetupCosts: 6000,
};

const baseUser: UserFinancialContext = {
  monthlyIncome: 110000,
  nonHousingLivingExpenses: 35000,
  monthlySavingsTarget: 25000,
  currentSavings: 300000,
  customHousingRatioPercentage: 30,
};

describe('Phase 2C-C — AI Advisor Reliability', () => {
  describe('Finding E: Readiness & validation helpers reject invalid monthlyRent and income', () => {
    it('rejects null, undefined, zero, negative, NaN, and Infinity monthlyRent while preserving valid positive finite rent', () => {
      assert.equal(hasValidPropertyRent(null), false);
      assert.equal(hasValidPropertyRent(undefined), false);
      assert.equal(isAdvisoryReady(null, baseUser), false);

      const invalidRents: Array<number | null | undefined> = [
        null,
        undefined,
        0,
        -1,
        -25000,
        Number.NaN,
        Number.POSITIVE_INFINITY,
        Number.NEGATIVE_INFINITY,
      ];

      for (const badRent of invalidRents) {
        const candidate = { ...baseProperty, monthlyRent: badRent as number };
        assert.equal(hasValidPropertyRent(candidate), false, `Expected hasValidPropertyRent false for ${String(badRent)}`);
        assert.equal(isAdvisoryReady(candidate, baseUser), false, `Expected isAdvisoryReady false for ${String(badRent)}`);
        const validation = validateAdvisoryInputs(candidate, baseUser);
        assert.equal(validation.valid, false);
        if (!validation.valid) {
          assert.equal(validation.reason, 'invalid-rent');
          assert.match(validation.message, /monthly rent greater than/i);
        }
      }

      assert.equal(hasValidPropertyRent(baseProperty), true);
      assert.equal(hasValidUserIncome(baseUser), true);
      assert.equal(isAdvisoryReady(baseProperty, baseUser), true);
      assert.deepEqual(validateAdvisoryInputs(baseProperty, baseUser), { valid: true });
    });

    it('rejects invalid income and negative/non-finite optional property or user fields cleanly', () => {
      const missingPropCheck = validateAdvisoryInputs(null, baseUser);
      assert.equal(missingPropCheck.valid, false);
      if (!missingPropCheck.valid) {
        assert.equal(missingPropCheck.reason, 'missing-property');
      }

      for (const badIncome of [0, -100, Number.NaN, Number.POSITIVE_INFINITY]) {
        const badUserCheck = validateAdvisoryInputs(baseProperty, {
          ...baseUser,
          monthlyIncome: badIncome,
        });
        assert.equal(badUserCheck.valid, false);
        if (!badUserCheck.valid) {
          assert.equal(badUserCheck.reason, 'missing-income');
        }
      }

      const negMaintenance = validateAdvisoryInputs(
        { ...baseProperty, maintenanceCharges: -500 },
        baseUser
      );
      assert.equal(negMaintenance.valid, false);

      const nanCustomRatio = validateAdvisoryInputs(baseProperty, {
        ...baseUser,
        customHousingRatioPercentage: Number.NaN,
      });
      assert.equal(nanCustomRatio.valid, false);
    });
  });

  describe('Finding D: Deterministic context fingerprint includes customHousingRatioPercentage & secondary property fees', () => {
    it('changes when customHousingRatioPercentage changes', () => {
      const fp30 = buildAdvisorContextFingerprint(baseProperty, {
        ...baseUser,
        customHousingRatioPercentage: 30,
      });
      const fp25 = buildAdvisorContextFingerprint(baseProperty, {
        ...baseUser,
        customHousingRatioPercentage: 25,
      });
      const fpUndef = buildAdvisorContextFingerprint(baseProperty, {
        ...baseUser,
        customHousingRatioPercentage: undefined,
      });

      assert.notEqual(fp30, fp25);
      assert.notEqual(fp30, fpUndef);
    });

    it('changes when any secondary property fee or expense changes even when propertyId and monthlyRent match', () => {
      const baseFp = buildAdvisorContextFingerprint(baseProperty, baseUser);

      const secondaryFeeMutations: Array<Partial<PropertyFinancialProfile>> = [
        { maintenanceCharges: 4500 },
        { utilityExpenses: 4000 },
        { commuteExpenses: 3200 },
        { otherHousingExpenses: 1200 },
        { securityDeposit: 140000 },
        { brokerageFee: 17500 },
        { movingAndSetupCosts: 12000 },
      ];

      for (const patch of secondaryFeeMutations) {
        const mutatedFp = buildAdvisorContextFingerprint(
          { ...baseProperty, ...patch },
          baseUser
        );
        assert.notEqual(
          mutatedFp,
          baseFp,
          `Fingerprint must change when ${Object.keys(patch).join(', ')} changes`
        );
      }
    });

    it('produces stable identical fingerprints for equivalent contexts regardless of key order or presentation extras', () => {
      const propA: PropertyFinancialProfile = {
        propertyId: 'same-id',
        locality: 'Indiranagar',
        propertyTitle: 'Title One',
        monthlyRent: 30000,
        maintenanceCharges: 2000,
        utilityExpenses: undefined,
        commuteExpenses: 0,
        otherHousingExpenses: undefined,
        securityDeposit: 90000,
        brokerageFee: undefined,
        movingAndSetupCosts: 5000,
      };
      const propB = {
        movingAndSetupCosts: 5000,
        securityDeposit: 90000,
        commuteExpenses: -0,
        maintenanceCharges: 2000,
        monthlyRent: 30000,
        locality: 'Indiranagar',
        propertyId: 'same-id',
        propertyTitle: 'Different Display Title Only',
        brokerageFee: null,
        irrelevantUiTag: 'teal-badge',
      } as unknown as PropertyFinancialProfile;

      const userA: UserFinancialContext = {
        monthlyIncome: 100000,
        nonHousingLivingExpenses: 30000,
        monthlySavingsTarget: undefined,
        currentSavings: 200000,
        customHousingRatioPercentage: 30,
      };
      const userB = {
        customHousingRatioPercentage: 30,
        currentSavings: 200000,
        monthlySavingsTarget: null,
        nonHousingLivingExpenses: 30000,
        monthlyIncome: 100000,
        presentationOnlyFlag: true,
      } as unknown as UserFinancialContext;

      assert.equal(
        buildAdvisorContextFingerprint(propA, userA),
        buildAdvisorContextFingerprint(propB, userB)
      );
      assert.equal(
        buildAdvisorContextFingerprint(null, userA),
        buildAdvisorContextFingerprint(undefined, userB)
      );
    });
  });

  describe('Findings A & B: Async independent settlement, retry preservation, and stale-response protection simulations', () => {
    it('handles independent Promise.allSettled success/failure across diagnosis and stress test without discarding valid data', async () => {
      const runBatch = async (
        diagFn: (signal: AbortSignal) => Promise<string>,
        stressFn: (signal: AbortSignal) => Promise<string>
      ) => {
        let diagnosis: string | null = null;
        let stressTest: string | null = null;
        let diagnosisError: string | null = null;
        let stressError: string | null = null;
        let isLoadingDiagnosis = true;
        let isLoadingStress = true;

        const diagGuard = createRequestGuard();
        const stressGuard = createRequestGuard();
        const dReq = diagGuard.begin();
        const sReq = stressGuard.begin();

        const runDiag = async () => {
          try {
            const res = await diagFn(dReq.signal);
            if (diagGuard.isCurrent(dReq.seq)) diagnosis = res;
          } catch (err: any) {
            if (!isAbortError(err) && diagGuard.isCurrent(dReq.seq)) {
              diagnosis = null;
              diagnosisError = err.message;
            }
          } finally {
            if (diagGuard.isCurrent(dReq.seq)) isLoadingDiagnosis = false;
          }
        };

        const runStress = async () => {
          try {
            const res = await stressFn(sReq.signal);
            if (stressGuard.isCurrent(sReq.seq)) stressTest = res;
          } catch (err: any) {
            if (!isAbortError(err) && stressGuard.isCurrent(sReq.seq)) {
              stressError = err.message;
            }
          } finally {
            if (stressGuard.isCurrent(sReq.seq)) isLoadingStress = false;
          }
        };

        await Promise.allSettled([runDiag(), runStress()]);
        return { diagnosis, stressTest, diagnosisError, stressError, isLoadingDiagnosis, isLoadingStress };
      };

      // Case 1: Diagnosis fails, Stress succeeds
      const case1 = await runBatch(
        async () => {
          throw new Error('Gemini 502 Bad Gateway');
        },
        async () => 'stress-ok'
      );
      assert.equal(case1.diagnosis, null);
      assert.equal(case1.diagnosisError, 'Gemini 502 Bad Gateway');
      assert.equal(case1.stressTest, 'stress-ok');
      assert.equal(case1.stressError, null);
      assert.equal(case1.isLoadingDiagnosis, false);
      assert.equal(case1.isLoadingStress, false);

      // Case 2: Diagnosis succeeds, Stress fails
      const case2 = await runBatch(
        async () => 'diagnosis-ok',
        async () => {
          throw new Error('Stress solver timeout');
        }
      );
      assert.equal(case2.diagnosis, 'diagnosis-ok');
      assert.equal(case2.diagnosisError, null);
      assert.equal(case2.stressTest, null);
      assert.equal(case2.stressError, 'Stress solver timeout');
      assert.equal(case2.isLoadingDiagnosis, false);
      assert.equal(case2.isLoadingStress, false);

      // Case 3: Both fail independently with distinct error messages
      const case3 = await runBatch(
        async () => {
          throw new Error('Diagnosis rate limit exceeded');
        },
        async () => {
          throw new Error('Stress engine down');
        }
      );
      assert.equal(case3.diagnosis, null);
      assert.equal(case3.stressTest, null);
      assert.equal(case3.diagnosisError, 'Diagnosis rate limit exceeded');
      assert.equal(case3.stressError, 'Stress engine down');
    });

    it('preserves diagnosis & custom slider values across custom stress failure + retry and blocks stale out-of-order retry', async () => {
      const customGuard = createRequestGuard();
      const diagnosis = 'existing-diagnosis-result';
      let stressTest: string | null = 'baseline-stress-result';
      let stressError: string | null = null;
      let isLoadingStress = false;
      const sliderParams: CustomStressParams = {
        incomeReduction: 35,
        rentEscalation: 20,
        expenseInflation: 40,
      };
      let lastSubmittedParams: CustomStressParams | null = null;
      const recordedCalls: CustomStressParams[] = [];

      const executeCustomStress = async (
        params: CustomStressParams,
        fetcher: (signal: AbortSignal, p: CustomStressParams) => Promise<string>
      ) => {
        lastSubmittedParams = params;
        const { seq, signal } = customGuard.begin();
        isLoadingStress = true;
        stressError = null;
        try {
          recordedCalls.push(params);
          const result = await fetcher(signal, params);
          if (!signal.aborted && customGuard.isCurrent(seq)) {
            stressTest = result;
          }
        } catch (err: any) {
          if (!isAbortError(err) && customGuard.isCurrent(seq)) {
            stressError = err.message;
          }
        } finally {
          if (customGuard.isCurrent(seq)) {
            isLoadingStress = false;
          }
        }
      };

      // Step 1: First custom stress run fails
      await executeCustomStress(sliderParams, async () => {
        throw new Error('Temporary 503');
      });
      assert.equal(diagnosis, 'existing-diagnosis-result');
      assert.deepEqual(sliderParams, { incomeReduction: 35, rentEscalation: 20, expenseInflation: 40 });
      assert.equal(stressTest, 'baseline-stress-result');
      assert.equal(stressError, 'Temporary 503');
      assert.equal(isLoadingStress, false);

      // Step 2: Overlapping retries: Retry A resolves late with stale value, Retry B resolves first with fresh value
      let resolveRetryA!: (v: string) => void;
      let resolveRetryB!: (v: string) => void;

      const retryATask = executeCustomStress(
        lastSubmittedParams ?? DEFAULT_CUSTOM_STRESS_PARAMS,
        () => new Promise<string>((r) => {
          resolveRetryA = r;
        })
      );
      const retryBTask = executeCustomStress(
        { incomeReduction: 40, rentEscalation: 22, expenseInflation: 45 },
        () => new Promise<string>((r) => {
          resolveRetryB = r;
        })
      );

      resolveRetryB('retry-B-fresh-result');
      await retryBTask;
      resolveRetryA('retry-A-stale-result');
      await retryATask;

      assert.equal(stressTest, 'retry-B-fresh-result');
      assert.equal(stressError, null);
      assert.equal(diagnosis, 'existing-diagnosis-result');
      assert.deepEqual(recordedCalls[1], { incomeReduction: 35, rentEscalation: 20, expenseInflation: 40 });
    });
  });

  describe('Findings A–E: Production wiring checks across AiAdvisorPage, AiAdvisorQna, and HousingStressTestDashboard', () => {
    it('wires Promise.allSettled, independent error/retry banners, lifted stress controls, CSS hidden tabs, and strict readiness guards', () => {
      const pageSource = fs.readFileSync(
        path.join(rootDir, 'src', 'pages', 'AiAdvisorPage.tsx'),
        'utf-8'
      );
      const qnaSource = fs.readFileSync(
        path.join(rootDir, 'src', 'components', 'finance', 'AiAdvisorQna.tsx'),
        'utf-8'
      );
      const stressSource = fs.readFileSync(
        path.join(rootDir, 'src', 'components', 'finance', 'HousingStressTestDashboard.tsx'),
        'utf-8'
      );

      // Finding A: independent settlement & separate error states + retries
      assert.match(pageSource, /Promise\.allSettled\(\[/);
      assert.match(pageSource, /AI Diagnosis Notice:/);
      assert.match(pageSource, /Retry Diagnosis/);
      assert.match(pageSource, /Stress Simulation Notice:/);
      assert.match(pageSource, /Retry Stress Test/);

      // Finding B: custom stress retry preserves diagnosis & remembers lastSubmittedStressParamsRef
      assert.match(pageSource, /lastSubmittedStressParamsRef\.current\s*=\s*customParams\s*\?\?\s*null/);
      assert.match(
        pageSource,
        /handleRerunCustomStress\(lastSubmittedStressParamsRef\.current\s*\?\?\s*undefined\)/
      );
      const rerunFn = pageSource.slice(
        pageSource.indexOf('const handleRerunCustomStress ='),
        pageSource.indexOf('const handleRefineDiagnosis =')
      );
      assert.equal(rerunFn.includes('setDiagnosis('), false);

      // Finding C: persistent hidden tab containers + lifted stress slider controls
      assert.match(pageSource, /hidden=\{activeTab !== 'diagnosis'\}/);
      assert.match(pageSource, /hidden=\{activeTab !== 'stress'\}/);
      assert.match(pageSource, /hidden=\{activeTab !== 'qna'\}/);
      assert.match(pageSource, /customParams=\{customStressParams\}/);
      assert.match(pageSource, /onCustomParamsChange=\{setCustomStressParams\}/);
      assert.match(stressSource, /controlledCustomParams/);

      // Finding D: shared context fingerprint usage in Q&A & page
      assert.match(qnaSource, /buildAdvisorContextFingerprint\(property,\s*userProfile\)/);
      assert.match(pageSource, /buildAdvisorContextFingerprint\(/);

      // Finding E: strict readiness validation on page & Q&A
      assert.match(pageSource, /validateAdvisoryInputs\(/);
      assert.match(pageSource, /isAdvisoryReady\(property,\s*userProfile\)/);
      assert.match(pageSource, /Invalid Rent/);
      assert.match(qnaSource, /isAdvisoryReady\(property,\s*userProfile\)/);
      assert.match(qnaSource, /validateAdvisoryInputs\(property,\s*userProfile\)/);
    });
  });
});
