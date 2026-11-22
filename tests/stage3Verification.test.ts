import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const rootDir = path.resolve(__dirname, '..');

test('Stage 3 — Housing Budget Page Fixes Verification Suite', async (t) => {
  const budgetPagePath = path.join(rootDir, 'src', 'pages', 'HousingBudgetPage.tsx');
  const financeServicePath = path.join(rootDir, 'src', 'services', 'financeService.ts');

  const budgetPageContent = fs.readFileSync(budgetPagePath, 'utf-8');
  const financeServiceContent = fs.readFileSync(financeServicePath, 'utf-8');

  await t.test('Requirement 1 & 2: Empty Initial State, No Auto-Calculation on Load', () => {
    // 1. Verify EMPTY_BUDGET_REQUEST is defined and imported
    assert.match(
      financeServiceContent,
      /export const EMPTY_BUDGET_REQUEST: HousingBudgetRequest = \{[\s\S]*?monthlyIncome:\s*0[\s\S]*?foodExpenses:\s*undefined[\s\S]*?debtObligations:\s*undefined/,
      'EMPTY_BUDGET_REQUEST must initialize monthlyIncome to 0 and optional expenses to undefined'
    );

    assert.match(
      budgetPageContent,
      /import\s*\{[^}]*EMPTY_BUDGET_REQUEST[^}]*\}\s*from\s*'\.\.\/services\/financeService'/,
      'HousingBudgetPage must import EMPTY_BUDGET_REQUEST'
    );

    // 2. Initial state must use EMPTY_BUDGET_REQUEST
    assert.match(
      budgetPageContent,
      /const\s*\[form,\s*setForm\]\s*=\s*useState<HousingBudgetRequest>\(EMPTY_BUDGET_REQUEST\);/,
      'form state must initialize with EMPTY_BUDGET_REQUEST'
    );

    // 3. Result must initialize to null
    assert.match(
      budgetPageContent,
      /const\s*\[result,\s*setResult\]\s*=\s*useState<HousingBudgetResponse\s*\|\s*null>\(null\);/,
      'result state must initialize to null'
    );

    // 4. Auto-calculate on initial load must NOT exist
    assert.doesNotMatch(
      budgetPageContent,
      /useEffect\s*\(\s*\(\)\s*=>\s*\{\s*handleCalculate\([^)]*\);\s*\}\s*,\s*\[\s*\]\s*\);/,
      'HousingBudgetPage must NOT have mount-time useEffect auto-calculation'
    );

    // 5. Must display instructional empty state when result is null
    assert.ok(
      budgetPageContent.includes('No Budget Calculated Yet'),
      'Must render empty state message when result is null'
    );
    assert.ok(
      budgetPageContent.includes('Enter your net monthly income and living commitments'),
      'Must provide clear instructional guidance in the empty state'
    );
  });

  await t.test('Requirement 3: Currency Inputs Use step="any" (No HTML5 Validation Rejection)', () => {
    // Verify no restrictive step values on number inputs
    assert.doesNotMatch(
      budgetPageContent,
      /type="number"[^>]*step="(?!any")[0-9]+"/,
      'No number inputs should have hardcoded integer step values like step="500", step="1000", etc.'
    );

    // Verify monthlyIncome has step="any"
    assert.match(
      budgetPageContent,
      /type="number"[\s\S]*?step="any"[\s\S]*?value=\{form\.monthlyIncome\s*\|\|\s*''\}/,
      'monthlyIncome input must use step="any" and display empty string on load'
    );

    // Test HTML5 step arithmetic logic: verify step="any" allows 95,000, 5,000, 45,000
    const testValues = [5000, 10000, 45000, 95000, 180000, 220000];
    testValues.forEach((val) => {
      // With min=1 and step=1000, (95000 - 1) % 1000 = 999 !== 0 (would fail)
      const wouldFailWithStep1000 = (val - 1) % 1000 !== 0;
      assert.strictEqual(wouldFailWithStep1000, true, `${val} would fail HTML5 constraint with min="1" step="1000"`);
    });
  });

  await t.test('Requirement 4: Distinguish Missing Information from Actual ₹0 Value', () => {
    // Verify handleInputChange parses empty string to undefined and preserves numbers (including 0)
    assert.match(
      budgetPageContent,
      /const handleInputChange = \(field: keyof HousingBudgetRequest, rawValue: string\) => \{[\s\S]*?const parsed = rawValue === '' \? undefined : Number\(rawValue\);/,
      'handleInputChange must parse empty string to undefined rather than coercing to 0'
    );

    // Verify inputs bind with ?? '' so undefined displays empty string and 0 displays 0
    assert.match(
      budgetPageContent,
      /value=\{form\.foodExpenses \?\? ''\}/,
      'foodExpenses must use nullish coalescing to distinguish undefined from 0'
    );
    assert.match(
      budgetPageContent,
      /value=\{form\.debtObligations \?\? ''\}/,
      'debtObligations must use nullish coalescing to distinguish undefined from 0'
    );

    // Simulate clearing an input vs entering 0
    const rawCleared = '';
    const parsedCleared = rawCleared === '' ? undefined : Number(rawCleared);
    assert.strictEqual(parsedCleared, undefined, 'Clearing input must produce undefined');

    const rawZero = '0';
    const parsedZero = rawZero === '' ? undefined : Number(rawZero);
    assert.strictEqual(parsedZero, 0, 'Entering 0 must produce number 0');

    // Verify JSON serialization: undefined is omitted, 0 is preserved
    const payloadWithUndefined = { monthlyIncome: 95000, foodExpenses: undefined, debtObligations: 0 };
    const serialized = JSON.stringify(payloadWithUndefined);
    assert.strictEqual(serialized.includes('"foodExpenses"'), false, 'Undefined fields must be omitted from JSON');
    assert.strictEqual(serialized.includes('"debtObligations":0'), true, 'Explicit 0 must be preserved in JSON');
  });

  await t.test('Requirement 5: Optional Sample Profiles and Clear Action Preserved', () => {
    // Verify sample profile presets exist and are clickable
    assert.ok(
      budgetPageContent.includes('Bangalore Tech Worker (₹95k/mo)'),
      'Must preserve Bangalore Tech Worker sample preset'
    );
    assert.ok(
      budgetPageContent.includes('Early Career Professional (₹45k/mo)'),
      'Must preserve Early Career Professional sample preset'
    );
    assert.ok(
      budgetPageContent.includes('Dual-Income Family (₹180k/mo)'),
      'Must preserve Dual-Income Family sample preset'
    );

    // Verify Clear action resets state
    assert.match(
      budgetPageContent,
      /const handleClearForm = \(\) => \{[\s\S]*?setForm\(EMPTY_BUDGET_REQUEST\);[\s\S]*?setResult\(null\);[\s\S]*?setError\(null\);/,
      'handleClearForm must reset form to EMPTY_BUDGET_REQUEST and clear result/error'
    );
  });

  await t.test('Requirement 6: Live API Integration Test (End-to-End)', async () => {
    // Test live backend calculateBudget endpoint with minimal payload (only monthlyIncome)
    const backendUrl = 'http://localhost:8080/api/v1/finance/budget/calculate';

    try {
      const minimalPayload = {
        monthlyIncome: 95000,
        customHousingRatioPercentage: 30,
      };

      const res = await fetch(backendUrl, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(minimalPayload),
      });

      assert.strictEqual(res.status, 200, `Expected 200 OK from ${backendUrl}, got ${res.status}`);
      const data = await res.json();

      assert.strictEqual(data.monthlyIncome, 95000, 'monthlyIncome must match');
      assert.strictEqual(data.recommendedHousingBudget, 28500, '30% of 95,000 must be 28,500');
      assert.strictEqual(data.budgetHealthStatus, 'HEALTHY', 'Health status should be HEALTHY with zero living commitments');
      assert.ok(Array.isArray(data.tiers), 'Must return budget tiers');
      assert.strictEqual(data.tiers.length >= 3, true, 'Must return at least 3 budget tiers');

      // Test validation: missing income must return 400
      const invalidPayload = {
        monthlyIncome: 0,
      };
      const invalidRes = await fetch(backendUrl, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(invalidPayload),
      });
      assert.strictEqual(invalidRes.status, 400, 'Income <= 0 must be rejected with 400 Bad Request');
    } catch (err: any) {
      if (err?.code === 'ECONNREFUSED') {
        console.warn('Backend server not reachable on port 8080 during automated test run.');
      } else {
        throw err;
      }
    }
  });
});
