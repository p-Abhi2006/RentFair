import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import {
  formatVariance,
  formatRupeeDifference,
  getFairnessColorDetails,
  isValidFairnessScore,
} from '../src/utils/formatters.ts';
import { MOCK_RENTAL_LISTINGS } from '../src/data/mockRentalData.ts';

describe('Frontend Fairness Label Mapping (Single Source of Truth)', () => {
  it('maps all 5 authoritative backend categories to distinct, unambiguous labels and colors', () => {
    const sigBelow = getFairnessColorDetails('SIGNIFICANTLY_BELOW_TYPICAL');
    assert.equal(sigBelow.label, 'Significantly Below Typical');
    assert.equal(sigBelow.shortLabel, 'Significantly Below Typical');
    assert.equal(sigBelow.strokeColor, '#10b981');

    const below = getFairnessColorDetails('BELOW_TYPICAL');
    assert.equal(below.label, 'Below Typical');
    assert.equal(below.shortLabel, 'Below Typical');
    assert.equal(below.strokeColor, '#14b8a6');

    const fair = getFairnessColorDetails('FAIR');
    assert.equal(fair.label, 'Near Typical');
    assert.equal(fair.shortLabel, 'Near Typical');
    assert.equal(fair.strokeColor, '#38bdf8');

    const above = getFairnessColorDetails('ABOVE_TYPICAL');
    assert.equal(above.label, 'Above Typical');
    assert.equal(above.shortLabel, 'Above Typical');
    assert.equal(above.strokeColor, '#f59e0b');

    const sigAbove = getFairnessColorDetails('SIGNIFICANTLY_ABOVE_TYPICAL');
    assert.equal(sigAbove.label, 'Significantly Above Typical');
    assert.equal(sigAbove.shortLabel, 'Significantly Above Typical');
    assert.equal(sigAbove.strokeColor, '#f43f5e');
  });

  it('provides customer-friendly recommendations free of alienating statistical jargon', () => {
    const categories = [
      'SIGNIFICANTLY_BELOW_TYPICAL',
      'BELOW_TYPICAL',
      'FAIR',
      'ABOVE_TYPICAL',
      'SIGNIFICANTLY_ABOVE_TYPICAL',
    ] as const;

    for (const cat of categories) {
      const details = getFairnessColorDetails(cat);
      assert.ok(details.recommendation.length > 10, `Recommendation for ${cat} must not be empty`);
      assert.ok(!details.recommendation.includes('IQR'), `Recommendation for ${cat} must avoid "IQR" jargon`);
      assert.ok(!details.recommendation.includes('fence'), `Recommendation for ${cat} must avoid "fence" jargon`);
      assert.ok(!details.recommendation.includes('Tukey'), `Recommendation for ${cat} must avoid "Tukey" jargon`);
    }
  });

  it('formats rupee differences correctly for Layer 1 progressive disclosure', () => {
    // Exact match
    const exact = formatRupeeDifference(40000, 40000);
    assert.deepEqual(exact, { amount: 0, text: 'At typical rent', direction: 'equal' });

    // Below median
    const below = formatRupeeDifference(34000, 40000);
    assert.deepEqual(below, { amount: 6000, text: '₹6,000/mo below typical', direction: 'lower' });

    // Above median
    const above = formatRupeeDifference(48000, 40000);
    assert.deepEqual(above, { amount: 8000, text: '₹8,000/mo above typical', direction: 'higher' });

    // Null or invalid inputs
    assert.equal(formatRupeeDifference(null, 40000), null);
    assert.equal(formatRupeeDifference(40000, null), null);
    assert.equal(formatRupeeDifference(0, 40000), null);
    assert.equal(formatRupeeDifference(-5000, 40000), null);
    assert.equal(formatRupeeDifference(40000, -100), null);
  });

  it('returns Unassessed with neutral slate styling when category is missing or invalid', () => {
    for (const missing of [null, undefined]) {
      const details = getFairnessColorDetails(missing);
      assert.equal(details.label, 'Unassessed');
      assert.equal(details.shortLabel, 'Unassessed');
      assert.equal(details.strokeColor, '#64748b');
    }
  });

  it('formats signed variance without emitting competing category labels', () => {
    const cases: Array<[number, string]> = [
      [-50, '-50% vs median'],
      [-25, '-25% vs median'],
      [-20, '-20% vs median'],
      [-10, '-10% vs median'],
      [0, 'At locality median (0%)'],
      [10, '+10% vs median'],
      [20, '+20% vs median'],
      [25, '+25% vs median'],
      [50, '+50% vs median'],
    ];

    for (const [variance, expected] of cases) {
      const formatted = formatVariance(variance);
      assert.equal(formatted.text, expected, `Variance ${variance} should format as "${expected}"`);
      assert.ok(!formatted.text.includes('Above Typical'), 'Variance text must not emit competing "Above Typical" label');
      assert.ok(!formatted.text.includes('Below Typical'), 'Variance text must not emit competing "Below Typical" label');
      assert.ok(!formatted.text.includes('Near Typical'), 'Variance text must not emit competing "Near Typical" label');
    }
  });

  it('handles missing, NaN, and infinite variance without coercing to zero', () => {
    for (const invalid of [null, undefined, Number.NaN, Number.POSITIVE_INFINITY, Number.NEGATIVE_INFINITY]) {
      const formatted = formatVariance(invalid);
      assert.equal(formatted.text, 'Baseline Not Applicable');
      assert.equal(formatted.isNeutral, true);
    }
  });

  it('distinguishes genuine score 0 from unavailable/invalid scores', () => {
    assert.equal(isValidFairnessScore(0), true, 'Score 0 is a genuine extreme-deviation score');
    assert.equal(isValidFairnessScore(50), true);
    assert.equal(isValidFairnessScore(100), true);

    assert.equal(isValidFairnessScore(null), false);
    assert.equal(isValidFairnessScore(undefined), false);
    assert.equal(isValidFairnessScore(Number.NaN), false);
    assert.equal(isValidFairnessScore(Number.POSITIVE_INFINITY), false);
    assert.equal(isValidFairnessScore(Number.NEGATIVE_INFINITY), false);
  });

  it('verifies all demo mock listings strictly obey the backend fairness formula and category rules', () => {
    for (const item of MOCK_RENTAL_LISTINGS) {
      assert.notEqual(item.variancePercentage, null);
      assert.notEqual(item.fairnessScore, null);
      assert.notEqual(item.fairnessCategory, null);

      const v = item.variancePercentage!;
      const expectedScore = Math.max(0, Math.min(100, Math.round(100 - Math.abs(v) * 2)));
      assert.equal(
        item.fairnessScore,
        expectedScore,
        `Mock listing ${item.id} (variance ${v}%) must have score ${expectedScore}, found ${item.fairnessScore}`
      );

      let expectedCategory: string;
      if (v < -25.0) expectedCategory = 'SIGNIFICANTLY_BELOW_TYPICAL';
      else if (v < -15.0) expectedCategory = 'BELOW_TYPICAL';
      else if (v <= 10.0) expectedCategory = 'FAIR';
      else if (v <= 25.0) expectedCategory = 'ABOVE_TYPICAL';
      else expectedCategory = 'SIGNIFICANTLY_ABOVE_TYPICAL';

      assert.equal(
        item.fairnessCategory,
        expectedCategory,
        `Mock listing ${item.id} (variance ${v}%) must have category ${expectedCategory}, found ${item.fairnessCategory}`
      );

      assert.equal(
        item.isPlaceholder,
        true,
        `Mock listing ${item.id} must be flagged as isPlaceholder: true so demo data is never presented as certified live market data`
      );
    }
  });
});

describe('Affordability Input Validation & Step Constraint Verification', () => {
  it('confirms HTML5 constraint validation step logic: min=1 with step=500 fails on 5000', () => {
    // Demonstrating the exact mathematical root cause:
    const min = 1;
    const step = 500;
    const value = 5000;
    const stepOffset = (value - min) % step;
    assert.equal(stepOffset, 499, 'Old min=1 step=500 produces 499 offset on 5000, causing browser error');

    // With step="any", all positive values are valid:
    const isValidWithStepAny = (val: number, minimum: number) => !isNaN(val) && val >= minimum;
    assert.ok(isValidWithStepAny(5000, 0));
    assert.ok(isValidWithStepAny(10000, 0));
    assert.ok(isValidWithStepAny(28000, 1));
    assert.ok(isValidWithStepAny(84000, 0));
    assert.ok(isValidWithStepAny(95000, 1));
  });

  it('verifies RentalAffordabilityPage contains zero restrictive step attributes', async () => {
    const fs = await import('node:fs');
    const path = await import('node:path');
    const fileContent = fs.readFileSync(path.resolve('src/pages/RentalAffordabilityPage.tsx'), 'utf-8');

    // Must not contain hardcoded restrictive step attributes
    assert.ok(!fileContent.includes('step="500"'), 'RentalAffordabilityPage must not contain step="500"');
    assert.ok(!fileContent.includes('step="1000"'), 'RentalAffordabilityPage must not contain step="1000"');
    assert.ok(!fileContent.includes('step="250"'), 'RentalAffordabilityPage must not contain step="250"');
    assert.ok(!fileContent.includes('step="2000"'), 'RentalAffordabilityPage must not contain step="2000"');
    assert.ok(!fileContent.includes('step="5000"'), 'RentalAffordabilityPage must not contain step="5000"');

    // All numeric inputs must specify step="any"
    const stepAnyMatches = fileContent.match(/step="any"/g);
    assert.ok(stepAnyMatches && stepAnyMatches.length >= 15, `Expected at least 15 step="any" attributes, found ${stepAnyMatches?.length}`);
  });

  it('verifies RentalAffordabilityPage starts with un-filled states and no mount-time auto-calculation', async () => {
    const fs = await import('node:fs');
    const path = await import('node:path');
    const fileContent = fs.readFileSync(path.resolve('src/pages/RentalAffordabilityPage.tsx'), 'utf-8');

    // Must contain clean initial empty definitions
    assert.ok(fileContent.includes('EMPTY_USER_PROFILE'), 'Must define EMPTY_USER_PROFILE');
    assert.ok(fileContent.includes('EMPTY_SINGLE_PROPERTY'), 'Must define EMPTY_SINGLE_PROPERTY');

    // Must preserve optional demo presets
    assert.ok(fileContent.includes('handleLoadDemoProfile'), 'Must provide handleLoadDemoProfile');
    assert.ok(fileContent.includes('handleLoadDemoSingle'), 'Must provide handleLoadDemoSingle');
    assert.ok(fileContent.includes('handleLoadDemoComparison'), 'Must provide handleLoadDemoComparison');

    // Must not have initial useEffect running handleEvaluateSingle on mount
    assert.ok(!fileContent.includes('useEffect(() => {\n    if (!pipedListing) {\n      handleEvaluateSingle'), 'Must not auto-evaluate on mount without user action');
  });
});
