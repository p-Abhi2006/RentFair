import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import {
  applyBudgetFormChange,
  applyPipedListingToAdvisorSession,
  applyPipedListingToAffordabilitySession,
  applyUserProfileChange,
  createInitialAdvisorSession,
  createInitialAffordabilitySession,
  createInitialFinancialSession,
  createInitialMarketCompareSession,
  invalidateAffordabilityResults,
  reconcileAdvisorSessionForContext,
} from '../src/utils/financialSync.ts';
import { buildAdvisorContextFingerprint } from '../src/utils/advisorState.ts';
import type {
  AiDiagnosisResponse,
  HousingBudgetResponse,
  HousingStressTestResponse,
  PropertyFinancialProfile,
  UserFinancialContext,
} from '../src/types/finance.ts';
import type { RentalListing } from '../src/types/rental.ts';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const rootDir = path.resolve(__dirname, '..');

const sampleProperty: PropertyFinancialProfile = {
  propertyId: 'prop-wf-1',
  propertyTitle: '2 BHK Whitefield',
  locality: 'Whitefield',
  monthlyRent: 28000,
  maintenanceCharges: 3500,
  utilityExpenses: 2500,
  commuteExpenses: 1500,
  otherHousingExpenses: 0,
  securityDeposit: 84000,
  brokerageFee: 0,
  movingAndSetupCosts: 6000,
};

const sampleListingA: RentalListing = {
  id: 'listing-a',
  title: '2 BHK Indiranagar Flat',
  locality: 'Indiranagar',
  city: 'Bangalore',
  bhk: 2,
  propertyType: 'APARTMENT',
  rentAmount: 42000,
  depositAmount: 150000,
  areaSqft: 1100,
  furnishing: 'SEMI_FURNISHED',
  sourcePlatform: 'MagicBricks',
  listingUrl: 'https://example.com/a',
  fairnessScore: 82,
  fairnessLabel: 'FAIR',
  localityMedianRent: 40000,
  rentDeviationPct: 5,
};

const sampleListingB: RentalListing = {
  ...sampleListingA,
  id: 'listing-b',
  title: '1 BHK HSR Studio',
  locality: 'HSR Layout',
  bhk: 1,
  rentAmount: 24000,
  depositAmount: 72000,
};

const sampleDiagnosis: AiDiagnosisResponse = {
  executiveVerdict: 'RECOMMENDED',
  verdictHeadline: 'Comfortable fit with healthy buffer',
  financialDiagnosisSummary: 'Rent stays within 30% of net monthly income.',
  cashFlowAssessment: 'Positive monthly surplus.',
  moveInRiskAssessment: 'Manageable deposit drain.',
  stressResilienceAssessment: 'Survives -15% income shock.',
  negotiationLeveragePoints: ['Longer lease term'],
  actionableRecommendations: ['Keep 6 months reserve'],
  dataQualityDisclosures: [],
  calculationReferences: {
    monthlyIncome: 120000,
    totalMonthlyHousingOutflow: 35500,
    remainingMonthlyDisposableCash: 44500,
    rentToIncomeRatio: 23.3,
    housingCostToIncomeRatio: 29.6,
    totalMoveInCost: 90000,
    remainingSavingsAfterMoveIn: 210000,
    emergencyRunwayMonths: 6.5,
    stressResilienceGrade: 'RESILIENT',
    compoundCrisisDisposableIncome: 18000,
  },
  provenance: 'GEMINI_AI',
  modelName: 'gemini-3.8-flash',
  generatedAt: '2026-12-08T10:00:00Z',
};

const sampleStressTest = {
  property: sampleProperty,
  userProfile: { monthlyIncome: 120000 },
  baselinePosition: {
    scenarioName: 'Baseline',
    scenarioDescription: 'Current position',
    monthlyIncome: 120000,
    monthlyHousingCost: 35500,
    nonHousingLivingExpenses: 40000,
    monthlySavingsTarget: 20000,
    remainingDisposableCash: 24500,
    housingCostToIncomeRatio: 29.6,
    liquidSavingsRemaining: 210000,
    emergencyRunwayMonths: 6.5,
    viabilityStatus: 'COMFORTABLE',
    statusExplanation: 'Healthy cash flow',
  },
  resilienceGrade: 'RESILIENT',
  resilienceSummary: 'Handles shocks cleanly.',
  keyRiskFactors: [],
  protectiveStrengths: ['Low rent ratio'],
} as unknown as HousingStressTestResponse;

describe('Phase 2C-F — Cross-Page Financial Sync & AI Advisor State Preservation', () => {
  describe('1. Pure Financial Synchronization Rules (financialSync.ts)', () => {
    it('initializes empty session states without pre-populated financial data', () => {
      const fin = createInitialFinancialSession();
      assert.equal(fin.budgetForm.monthlyIncome, 0);
      assert.equal(fin.budgetForm.foodExpenses, undefined);
      assert.equal(fin.budgetResult, null);
      assert.equal(fin.userProfile.monthlyIncome, 0);
      assert.equal(fin.userProfile.nonHousingLivingExpenses, undefined);

      const adv = createInitialAdvisorSession();
      assert.equal(adv.activeTab, 'diagnosis');
      assert.equal(adv.property, null);
      assert.equal(adv.diagnosis, null);
      assert.equal(adv.diagnosisFingerprint, null);
      assert.equal(adv.stressTest, null);
      assert.equal(adv.stressTestFingerprint, null);
      assert.deepEqual(adv.qnaHistory, []);

      const aff = createInitialAffordabilitySession();
      assert.equal(aff.activeMode, 'single');
      assert.equal(aff.singleResult, null);
      assert.deepEqual(aff.comparisonProperties, []);

      const mc = createInitialMarketCompareSession();
      assert.equal(mc.comparisonData, null);
      assert.equal(mc.selectedLocations.length, 4);
    });

    it('syncs Housing Budget itemized expenses & scalars into UserFinancialContext without fabricating omitted fields', () => {
      const initial = createInitialFinancialSession();

      // Omitted itemized expenses remain undefined in UserFinancialContext
      const incomeOnly = applyBudgetFormChange(initial, {
        ...initial.budgetForm,
        monthlyIncome: 120000,
      });
      assert.equal(incomeOnly.userProfile.monthlyIncome, 120000);
      assert.equal(incomeOnly.userProfile.nonHousingLivingExpenses, undefined);

      // Itemized expenses sum deterministically into nonHousingLivingExpenses
      const withExpenses = applyBudgetFormChange(incomeOnly, {
        ...incomeOnly.budgetForm,
        foodExpenses: 12000,
        transportationExpenses: 5000,
        utilityExpenses: 3000,
        debtObligations: 10000,
        otherExpenses: undefined,
        currentSavings: 300000,
        monthlySavingsTarget: 25000,
        customHousingRatioPercentage: 28,
      });

      assert.equal(withExpenses.userProfile.nonHousingLivingExpenses, 30000);
      assert.equal(withExpenses.userProfile.currentSavings, 300000);
      assert.equal(withExpenses.userProfile.monthlySavingsTarget, 25000);
      assert.equal(withExpenses.userProfile.customHousingRatioPercentage, 28);
      assert.equal(withExpenses.budgetResult, null);
    });

    it('syncs scalar edits from Affordability/Advisor back to Budget without fabricating itemized expenses and invalidates stale budgetResult', () => {
      const initial = createInitialFinancialSession();
      const budgetResult = {
        monthlyIncome: 120000,
        recommendedHousingBudget: 36000,
      } as HousingBudgetResponse;

      const withBudget = applyBudgetFormChange(
        initial,
        {
          ...initial.budgetForm,
          monthlyIncome: 120000,
          foodExpenses: 10000,
          currentSavings: 200000,
        },
        budgetResult
      );
      assert.equal(withBudget.budgetResult, budgetResult);

      // Editing aggregate nonHousingLivingExpenses alone must not fabricate itemized fields or clear budgetResult
      const aggregateEditOnly = applyUserProfileChange(withBudget, {
        ...withBudget.userProfile,
        nonHousingLivingExpenses: 45000,
      });
      assert.equal(aggregateEditOnly.budgetForm.foodExpenses, 10000);
      assert.equal(aggregateEditOnly.budgetForm.transportationExpenses, undefined);
      assert.equal(aggregateEditOnly.userProfile.nonHousingLivingExpenses, 45000);
      assert.equal(aggregateEditOnly.budgetResult, budgetResult);

      // Editing shared scalar (monthlyIncome) invalidates budgetResult while keeping itemized fields intact
      const incomeEdit = applyUserProfileChange(aggregateEditOnly, {
        ...aggregateEditOnly.userProfile,
        monthlyIncome: 140000,
      });
      assert.equal(incomeEdit.budgetForm.monthlyIncome, 140000);
      assert.equal(incomeEdit.budgetForm.foodExpenses, 10000);
      assert.equal(incomeEdit.budgetResult, null);
    });
  });

  describe('2. Per-Result AI Advisor Fingerprints & State Preservation', () => {
    it('preserves valid diagnosis, stressTest, activeTab, and Q&A history when context fingerprint is unchanged', () => {
      const user: UserFinancialContext = {
        monthlyIncome: 120000,
        nonHousingLivingExpenses: 40000,
        monthlySavingsTarget: 20000,
        currentSavings: 300000,
        customHousingRatioPercentage: 30,
      };
      const fp = buildAdvisorContextFingerprint(sampleProperty, user);
      const session = {
        ...createInitialAdvisorSession(),
        activeTab: 'qna' as const,
        property: sampleProperty,
        diagnosis: sampleDiagnosis,
        diagnosisFingerprint: fp,
        stressTest: sampleStressTest,
        stressTestFingerprint: fp,
        qnaHistory: [
          {
            question: 'Can I afford this?',
            response: null,
            isLoading: false,
            error: null,
            askedAt: '10:05',
          },
        ],
        qnaContextFingerprint: fp,
        qnaDraft: 'Draft question',
        customFocusArea: 'Negotiate deposit',
        showCalculationProof: true,
      };

      const reconciled = reconcileAdvisorSessionForContext(session, sampleProperty, user);
      assert.equal(reconciled, session);
      assert.equal(reconciled.activeTab, 'qna');
      assert.equal(reconciled.diagnosis, sampleDiagnosis);
      assert.equal(reconciled.stressTest, sampleStressTest);
      assert.equal(reconciled.qnaHistory.length, 1);
      assert.equal(reconciled.qnaDraft, 'Draft question');
      assert.equal(reconciled.customFocusArea, 'Negotiate deposit');
      assert.equal(reconciled.showCalculationProof, true);
    });

    it('invalidates stale diagnosis, stressTest, and Q&A history individually without reassigning old results to a new fingerprint', () => {
      const userBefore: UserFinancialContext = {
        monthlyIncome: 120000,
        nonHousingLivingExpenses: 40000,
        customHousingRatioPercentage: 30,
      };
      const oldFp = buildAdvisorContextFingerprint(sampleProperty, userBefore);
      const session = {
        ...createInitialAdvisorSession(),
        activeTab: 'stress' as const,
        property: sampleProperty,
        diagnosis: sampleDiagnosis,
        diagnosisFingerprint: oldFp,
        stressTest: sampleStressTest,
        stressTestFingerprint: oldFp,
        qnaHistory: [
          {
            question: 'Old question',
            response: null,
            isLoading: false,
            error: null,
            askedAt: '10:05',
          },
        ],
        qnaContextFingerprint: oldFp,
      };

      const userAfter: UserFinancialContext = {
        ...userBefore,
        monthlyIncome: 90000,
      };
      const reconciled = reconcileAdvisorSessionForContext(session, sampleProperty, userAfter);

      assert.equal(reconciled.diagnosis, null);
      assert.equal(reconciled.diagnosisFingerprint, null);
      assert.equal(reconciled.stressTest, null);
      assert.equal(reconciled.stressTestFingerprint, null);
      assert.deepEqual(reconciled.qnaHistory, []);
      assert.equal(reconciled.qnaContextFingerprint, null);
      assert.equal(reconciled.property, sampleProperty);
      assert.equal(reconciled.activeTab, 'stress');
    });

    it('applies piped listings once into session state and replaces cleanly when a genuinely new listing is piped', () => {
      const user: UserFinancialContext = { monthlyIncome: 120000 };
      const fpA = buildAdvisorContextFingerprint(
        {
          propertyId: sampleListingA.id,
          propertyTitle: sampleListingA.title,
          locality: sampleListingA.locality,
          monthlyRent: sampleListingA.rentAmount,
          securityDeposit: sampleListingA.depositAmount,
        },
        user
      );

      const initialAdv = {
        ...createInitialAdvisorSession(),
        diagnosis: sampleDiagnosis,
        diagnosisFingerprint: fpA,
      };
      const withListingA = applyPipedListingToAdvisorSession(initialAdv, sampleListingA, user);
      assert.equal(withListingA.property?.propertyId, 'listing-a');
      assert.equal(withListingA.diagnosis, sampleDiagnosis);

      // Piping a genuinely new listing B invalidates stale diagnosis from listing A
      const withListingB = applyPipedListingToAdvisorSession(withListingA, sampleListingB, user);
      assert.equal(withListingB.property?.propertyId, 'listing-b');
      assert.equal(withListingB.diagnosis, null);
      assert.equal(withListingB.diagnosisFingerprint, null);

      // Affordability piping resets to single mode and clears stale singleResult
      const affWithResult = {
        ...createInitialAffordabilitySession(),
        activeMode: 'compare' as const,
        singleResult: { overallVerdict: 'RECOMMENDED' } as never,
      };
      const affWithB = applyPipedListingToAffordabilitySession(affWithResult, sampleListingB);
      assert.equal(affWithB.activeMode, 'single');
      assert.equal(affWithB.singleProperty.propertyId, 'listing-b');
      assert.equal(affWithB.singleResult, null);
    });
  });

  describe('3. Source Wiring Verification for Async Fingerprint Guards & Piped Listing Consumption', () => {
    it('verifies AiAdvisorPage and AiAdvisorQna verify requestFingerprint === latestFingerprint before committing async results', () => {
      const advisorPageSource = fs.readFileSync(
        path.join(rootDir, 'src', 'pages', 'AiAdvisorPage.tsx'),
        'utf-8'
      );
      assert.match(advisorPageSource, /requestFingerprint !== latestFingerprint/);
      assert.match(advisorPageSource, /diagnosisFingerprint: requestFingerprint/);
      assert.match(advisorPageSource, /stressTestFingerprint: requestFingerprint/);
      assert.match(advisorPageSource, /onClearPipedListing\?\.\(\)/);

      const qnaSource = fs.readFileSync(
        path.join(rootDir, 'src', 'components', 'finance', 'AiAdvisorQna.tsx'),
        'utf-8'
      );
      assert.match(qnaSource, /requestFingerprint !== latestContextRef\.current/);
      assert.match(qnaSource, /!item\.isLoading/);
    });

    it('clears singleError and comparisonError alongside stale affordability results and avoids nested setState in App.tsx', () => {
      const dirtyAff = {
        ...createInitialAffordabilitySession(),
        activeMode: 'compare' as const,
        singleProperty: sampleProperty,
        comparisonProperties: [sampleProperty],
        singleResult: { overallVerdict: 'RECOMMENDED' } as never,
        singleError: 'Old single error',
        comparisonResult: { bestChoicePropertyId: 'prop-wf-1' } as never,
        comparisonError: 'Old comparison error',
      };

      const cleaned = invalidateAffordabilityResults(dirtyAff);
      assert.equal(cleaned.singleResult, null);
      assert.equal(cleaned.singleError, null);
      assert.equal(cleaned.comparisonResult, null);
      assert.equal(cleaned.comparisonError, null);
      assert.equal(cleaned.activeMode, 'compare');
      assert.equal(cleaned.singleProperty, sampleProperty);
      assert.deepEqual(cleaned.comparisonProperties, [sampleProperty]);

      const appSource = fs.readFileSync(
        path.join(rootDir, 'src', 'App.tsx'),
        'utf-8'
      );
      assert.match(appSource, /const handleBudgetFormChange = \(nextForm: HousingBudgetRequest\) => \{\s*const prev = financialSessionRef\.current;/);
      assert.doesNotMatch(appSource, /setFinancialSession\(\(prev\) => \{[\s\S]*?setAdvisorSession/);
      assert.match(appSource, /setAffordabilitySession\(invalidateAffordabilityResults\)/);
    });
  });
});
