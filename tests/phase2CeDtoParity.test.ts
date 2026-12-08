import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import {
  isOptionalNonNegativeFinite,
  isPositiveFinite,
} from '../src/utils/affordabilityState.ts';
import { validateAdvisoryInputs } from '../src/utils/advisorState.ts';
import { formatInrOrUnavailable } from '../src/utils/formatters.ts';
import type {
  AdvisorCalculationReferences,
  HousingBudgetRequest,
  MultiPropertyComparisonResponse,
  PropertyFinancialProfile,
  SingleAffordabilityResponse,
  UserFinancialContext,
} from '../src/types/finance.ts';
import type { MarketBaseline, MarketComparisonSummary } from '../src/types/rental.ts';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const rootDir = path.resolve(__dirname, '..');

const sampleProp: PropertyFinancialProfile = {
  propertyId: 'p-1',
  propertyTitle: '2 BHK Indiranagar',
  locality: 'Indiranagar',
  monthlyRent: 35000,
};

const sampleUser: UserFinancialContext = {
  monthlyIncome: 110000,
  nonHousingLivingExpenses: 35000,
  monthlySavingsTarget: 20000,
  currentSavings: undefined,
  customHousingRatioPercentage: 30,
};

describe('Phase 2C-E — DTO Parity & Null Handling', () => {
  describe('Nullable DTO representations & null emergency runway presentation', () => {
    it('supports null move-in savings/runway fields on SingleAffordabilityResponse, AdvisorCalculationReferences, MarketBaseline, and MarketComparisonSummary', () => {
      const singleNullSavings: Pick<
        SingleAffordabilityResponse,
        | 'currentLiquidSavings'
        | 'remainingSavingsAfterMoveIn'
        | 'moveInDrainPercentage'
        | 'postMoveInEmergencyRunwayMonths'
      > = {
        currentLiquidSavings: null,
        remainingSavingsAfterMoveIn: null,
        moveInDrainPercentage: null,
        postMoveInEmergencyRunwayMonths: null,
      };

      assert.equal(singleNullSavings.currentLiquidSavings, null);
      assert.equal(singleNullSavings.remainingSavingsAfterMoveIn, null);
      assert.equal(singleNullSavings.moveInDrainPercentage, null);
      assert.equal(singleNullSavings.postMoveInEmergencyRunwayMonths, null);

      assert.equal(
        formatInrOrUnavailable(singleNullSavings.remainingSavingsAfterMoveIn, 'Unavailable'),
        'Unavailable'
      );
      assert.equal(formatInrOrUnavailable(0, 'Unavailable'), '₹0');

      const formatRunway = (months: number | null) =>
        months != null ? `${months} months` : 'Unavailable';
      assert.equal(formatRunway(null), 'Unavailable');
      assert.equal(formatRunway(0), '0 months');
      assert.equal(formatRunway(4.5), '4.5 months');

      const refs: Pick<AdvisorCalculationReferences, 'remainingSavingsAfterMoveIn' | 'emergencyRunwayMonths'> = {
        remainingSavingsAfterMoveIn: null,
        emergencyRunwayMonths: null,
      };
      assert.equal(refs.remainingSavingsAfterMoveIn, null);

      const baselineAllBhk: Pick<MarketBaseline, 'bhk' | 'isPrototypeBaseline'> = {
        bhk: null,
        isPrototypeBaseline: false,
      };
      assert.equal(baselineAllBhk.bhk, null);

      const summaryNulls: MarketComparisonSummary = {
        lowestMedianRent: null,
        highestMedianRent: null,
        rentSpread: null,
        rentSpreadDescription: null,
        lowestPricePerSqft: null,
        highestPricePerSqft: null,
        pricePerSqftSpread: null,
        pricePerSqftSpreadDescription: null,
        observations: ['Insufficient priced data'],
      };
      assert.equal(summaryNulls.rentSpread, null);
    });

    it('guards postMoveInEmergencyRunwayMonths != null in RentalAffordabilityPage comparison cards', () => {
      const source = fs.readFileSync(
        path.join(rootDir, 'src', 'pages', 'RentalAffordabilityPage.tsx'),
        'utf-8'
      );
      assert.match(
        source,
        /evaluated\.postMoveInEmergencyRunwayMonths\s*!=\s*null\s*\?\s*`\$\{evaluated\.postMoveInEmergencyRunwayMonths\} months`\s*:\s*'Unavailable'/
      );
    });
  });

  describe('Best Choice comparison identity matching (valid IDs, blank IDs, duplicate titles)', () => {
    const matchEvaluation = (
      comparisonProperties: PropertyFinancialProfile[],
      comparisonResult: Pick<MultiPropertyComparisonResponse, 'evaluatedProperties' | 'bestChoicePropertyId'>
    ) => {
      return comparisonProperties.map((prop, idx) => {
        const propId = prop.propertyId?.trim();
        const hasAlignedList =
          comparisonResult.evaluatedProperties.length === comparisonProperties.length;
        const evaluated = propId
          ? comparisonResult.evaluatedProperties.find(
              (p) => p.property.propertyId?.trim() === propId
            )
          : hasAlignedList
          ? comparisonResult.evaluatedProperties[idx]
          : undefined;
        const bestId = comparisonResult.bestChoicePropertyId?.trim();
        const evaluatedId = evaluated?.property.propertyId?.trim();
        const isBest = Boolean(
          bestId &&
            evaluatedId &&
            bestId === evaluatedId &&
            (!propId || propId === evaluatedId)
        );
        return { evaluatedId, isBest };
      });
    };

    it('matches valid distinct IDs and rejects duplicate-title false positives', () => {
      const props: PropertyFinancialProfile[] = [
        { propertyId: 'id-a', propertyTitle: 'Same Title', monthlyRent: 30000 },
        { propertyId: 'id-b', propertyTitle: 'Same Title', monthlyRent: 24000 },
      ];
      const result: Pick<MultiPropertyComparisonResponse, 'evaluatedProperties' | 'bestChoicePropertyId'> = {
        bestChoicePropertyId: 'id-b',
        evaluatedProperties: [
          { property: { ...props[0] } } as SingleAffordabilityResponse,
          { property: { ...props[1] } } as SingleAffordabilityResponse,
        ],
      };

      const matched = matchEvaluation(props, result);
      assert.deepEqual(matched, [
        { evaluatedId: 'id-a', isBest: false },
        { evaluatedId: 'id-b', isBest: true },
      ]);
    });

    it('matches blank property IDs deterministically via aligned backend prop-1/prop-2 IDs and fails safely on malformed responses', () => {
      const blankProps: PropertyFinancialProfile[] = [
        { propertyId: '', propertyTitle: 'Shared Title', monthlyRent: 32000 },
        { propertyId: '   ', propertyTitle: 'Shared Title', monthlyRent: 22000 },
      ];
      const alignedResult: Pick<MultiPropertyComparisonResponse, 'evaluatedProperties' | 'bestChoicePropertyId'> = {
        bestChoicePropertyId: 'prop-2',
        evaluatedProperties: [
          { property: { ...blankProps[0], propertyId: 'prop-1' } } as SingleAffordabilityResponse,
          { property: { ...blankProps[1], propertyId: 'prop-2' } } as SingleAffordabilityResponse,
        ],
      };

      assert.deepEqual(matchEvaluation(blankProps, alignedResult), [
        { evaluatedId: 'prop-1', isBest: false },
        { evaluatedId: 'prop-2', isBest: true },
      ]);

      // Malformed / unaligned response length with blank IDs must fail safely without false Best Choice badge
      const malformedResult: Pick<MultiPropertyComparisonResponse, 'evaluatedProperties' | 'bestChoicePropertyId'> = {
        bestChoicePropertyId: 'prop-1',
        evaluatedProperties: [
          { property: { ...blankProps[0], propertyId: 'prop-1' } } as SingleAffordabilityResponse,
        ],
      };
      assert.deepEqual(matchEvaluation(blankProps, malformedResult), [
        { evaluatedId: undefined, isBest: false },
        { evaluatedId: undefined, isBest: false },
      ]);
    });

    it('wires strict ID / aligned-index Best Choice matching without propertyTitle fallback in RentalAffordabilityPage', () => {
      const source = fs.readFileSync(
        path.join(rootDir, 'src', 'pages', 'RentalAffordabilityPage.tsx'),
        'utf-8'
      );
      assert.doesNotMatch(source, /p\.property\.propertyTitle\s*===\s*prop\.propertyTitle/);
      assert.match(source, /comparisonResult\?\.evaluatedProperties\.length === comparisonProperties\.length/);
    });
  });

  describe('Housing Budget validation helpers & customHousingRatioPercentage 10-60 bounds', () => {
    const validateBudgetPayload = (payload: HousingBudgetRequest): string | null => {
      if (!isPositiveFinite(payload.monthlyIncome)) {
        return 'Please provide a valid monthly income greater than zero.';
      }
      const optionalFields: Array<{ key: keyof HousingBudgetRequest; label: string }> = [
        { key: 'foodExpenses', label: 'Food expenses' },
        { key: 'transportationExpenses', label: 'Transportation expenses' },
        { key: 'utilityExpenses', label: 'Utility expenses' },
        { key: 'debtObligations', label: 'Debt obligations' },
        { key: 'otherExpenses', label: 'Other expenses' },
        { key: 'currentSavings', label: 'Current savings' },
        { key: 'monthlySavingsTarget', label: 'Monthly savings goal' },
      ];
      for (const f of optionalFields) {
        if (!isOptionalNonNegativeFinite(payload[f.key])) {
          return `${f.label} must be a valid non-negative number.`;
        }
      }
      if (
        payload.customHousingRatioPercentage !== undefined &&
        payload.customHousingRatioPercentage !== null &&
        (typeof payload.customHousingRatioPercentage !== 'number' ||
          !Number.isFinite(payload.customHousingRatioPercentage) ||
          payload.customHousingRatioPercentage < 10 ||
          payload.customHousingRatioPercentage > 60)
      ) {
        return 'Custom housing ratio percentage must be between 10% and 60%.';
      }
      return null;
    };

    it('accepts omitted optional fields and valid zero optional expenses, while rejecting negative and non-finite inputs', () => {
      // Omitted optional fields
      assert.equal(validateBudgetPayload({ monthlyIncome: 95000 }), null);

      // Valid zero optional expenses
      assert.equal(
        validateBudgetPayload({
          monthlyIncome: 95000,
          foodExpenses: 0,
          transportationExpenses: 0,
          utilityExpenses: 0,
          debtObligations: 0,
          otherExpenses: 0,
          currentSavings: 0,
          monthlySavingsTarget: 0,
          customHousingRatioPercentage: 30,
        }),
        null
      );

      // Reject negative optional values
      for (const field of [
        'foodExpenses',
        'transportationExpenses',
        'utilityExpenses',
        'debtObligations',
        'otherExpenses',
        'currentSavings',
        'monthlySavingsTarget',
      ] as const) {
        const err = validateBudgetPayload({ monthlyIncome: 95000, [field]: -1 });
        assert.match(err ?? '', /non-negative number/i, `Expected rejection for negative ${field}`);
      }

      // Reject non-finite values on income and optional fields
      for (const nonFinite of [Number.NaN, Number.POSITIVE_INFINITY, Number.NEGATIVE_INFINITY]) {
        assert.match(
          validateBudgetPayload({ monthlyIncome: nonFinite }) ?? '',
          /monthly income greater than zero/i
        );
        assert.match(
          validateBudgetPayload({ monthlyIncome: 95000, foodExpenses: nonFinite }) ?? '',
          /non-negative number/i
        );
      }
    });

    it('enforces customHousingRatioPercentage 10-60 inclusive bounds in both Housing Budget and validateAdvisoryInputs (advisorState.ts)', () => {
      // Inclusive boundary acceptance: 10 and 60
      assert.equal(
        validateBudgetPayload({ monthlyIncome: 95000, customHousingRatioPercentage: 10 }),
        null
      );
      assert.equal(
        validateBudgetPayload({ monthlyIncome: 95000, customHousingRatioPercentage: 60 }),
        null
      );
      assert.deepEqual(
        validateAdvisoryInputs(sampleProp, { ...sampleUser, customHousingRatioPercentage: 10 }),
        { valid: true }
      );
      assert.deepEqual(
        validateAdvisoryInputs(sampleProp, { ...sampleUser, customHousingRatioPercentage: 60 }),
        { valid: true }
      );
      assert.deepEqual(
        validateAdvisoryInputs(sampleProp, { ...sampleUser, customHousingRatioPercentage: undefined }),
        { valid: true }
      );

      // Rejection below 10, above 60, and non-finite
      for (const badRatio of [9.99, 0, -5, 60.01, 100, Number.NaN, Number.POSITIVE_INFINITY, Number.NEGATIVE_INFINITY]) {
        const budgetErr = validateBudgetPayload({
          monthlyIncome: 95000,
          customHousingRatioPercentage: badRatio,
        });
        assert.match(
          budgetErr ?? '',
          /between 10% and 60%/i,
          `Budget validation must reject ratio ${String(badRatio)}`
        );

        const advisorRes = validateAdvisoryInputs(sampleProp, {
          ...sampleUser,
          customHousingRatioPercentage: badRatio,
        });
        assert.equal(
          advisorRes.valid,
          false,
          `Advisor validation must reject ratio ${String(badRatio)}`
        );
        if (!advisorRes.valid) {
          assert.equal(advisorRes.reason, 'invalid-optional');
          assert.match(advisorRes.message, /between 10% and 60%/i);
        }
      }

      // Confirm HousingBudgetPage.tsx wires isPositiveFinite & isOptionalNonNegativeFinite
      const budgetPageSource = fs.readFileSync(
        path.join(rootDir, 'src', 'pages', 'HousingBudgetPage.tsx'),
        'utf-8'
      );
      assert.match(budgetPageSource, /isPositiveFinite\(payload\.monthlyIncome\)/);
      assert.match(budgetPageSource, /isOptionalNonNegativeFinite\(payload\[field\.key\]\)/);
      assert.match(budgetPageSource, /payload\.customHousingRatioPercentage < 10 \|\|\s*payload\.customHousingRatioPercentage > 60/);
    });
  });
});
