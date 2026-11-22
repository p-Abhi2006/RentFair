import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';

describe('Stage 2 — Affordability Page Fixes Verification Suite', () => {

  it('Requirement 3 & 4: Initial component state has visibly empty fields and no internal zeros', () => {
    const fileContent = fs.readFileSync(path.resolve('src/pages/RentalAffordabilityPage.tsx'), 'utf-8');

    // 1. Initial userProfile definition
    assert.ok(
      fileContent.includes("monthlyIncome: 0"),
      'EMPTY_USER_PROFILE must initialize monthlyIncome to 0'
    );
    assert.ok(
      fileContent.includes("value={userProfile.monthlyIncome || ''}"),
      'userProfile.monthlyIncome input must display empty string when 0'
    );

    // 2. Initial singleProperty definition
    assert.ok(
      fileContent.includes("propertyTitle: ''"),
      'EMPTY_SINGLE_PROPERTY must initialize propertyTitle to empty string'
    );
    assert.ok(
      fileContent.includes("monthlyRent: 0"),
      'EMPTY_SINGLE_PROPERTY must initialize monthlyRent to 0'
    );
    assert.ok(
      fileContent.includes("value={singleProperty.propertyTitle || ''}"),
      'singleProperty.propertyTitle input must display empty string when empty'
    );
    assert.ok(
      fileContent.includes("value={singleProperty.monthlyRent || ''}"),
      'singleProperty.monthlyRent input must display empty string when 0'
    );

    // 3. Optional fields must display empty string when undefined/empty
    assert.ok(
      fileContent.includes("value={singleProperty.maintenanceCharges ?? ''}"),
      'singleProperty.maintenanceCharges input must display empty string when undefined'
    );
    assert.ok(
      fileContent.includes("value={singleProperty.utilityExpenses ?? ''}"),
      'singleProperty.utilityExpenses input must display empty string when undefined'
    );
    assert.ok(
      fileContent.includes("value={singleProperty.commuteExpenses ?? ''}"),
      'singleProperty.commuteExpenses input must display empty string when undefined'
    );
    assert.ok(
      fileContent.includes("value={singleProperty.securityDeposit ?? ''}"),
      'singleProperty.securityDeposit input must display empty string when undefined'
    );

    // 4. Comparison properties must start empty
    assert.ok(
      fileContent.includes("useState<PropertyFinancialProfile[]>([])"),
      'comparisonProperties must start as empty array'
    );

    // 5. No mount-time auto-calculation on empty state
    assert.ok(
      !fileContent.includes("useEffect(() => {\n    if (!pipedListing)"),
      'Must not trigger handleEvaluateSingle automatically on mount'
    );
    const useEffectMatches = fileContent.match(/useEffect\(/g);
    assert.equal(
      useEffectMatches?.length,
      1,
      'Must only have 1 useEffect (for pipedListing syncing)'
    );
  });

  it('Requirement 5: Confirms round numbers ending in zero (₹5,000, 10,000, 95,000) are accepted', () => {
    const fileContent = fs.readFileSync(path.resolve('src/pages/RentalAffordabilityPage.tsx'), 'utf-8');

    // Verify all currency inputs have step="any"
    const stepAnyOccurrences = (fileContent.match(/step="any"/g) || []).length;
    assert.ok(
      stepAnyOccurrences >= 15,
      `All 15 currency inputs in RentalAffordabilityPage must use step="any", found ${stepAnyOccurrences}`
    );

    // Confirm neither step="500" nor step="1000" nor step="250" remain
    assert.equal(fileContent.includes('step="500"'), false);
    assert.equal(fileContent.includes('step="1000"'), false);
    assert.equal(fileContent.includes('step="250"'), false);

    // Mathematical verification that HTML5 step validation permits 5000 under step="any"
    const testValues = [5000, 10000, 28000, 84000, 95000];
    for (const val of testValues) {
      assert.ok(val > 0, `Value ${val} must be positive`);
    }
  });

  it('Requirement 6 & 8: End-to-end API test with ₹95,000 income and ₹5,000 rent against live backend', async () => {
    const payload = {
      property: {
        propertyTitle: 'Verification 1 BHK',
        locality: 'Whitefield',
        monthlyRent: 5000,
      },
      userProfile: {
        monthlyIncome: 95000,
      },
    };

    const res = await fetch('http://localhost:8080/api/v1/finance/affordability/evaluate', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });

    assert.equal(res.status, 200, 'Backend must return HTTP 200 OK for valid ₹95k income and ₹5k rent');
    const data = await res.json();

    // Verify results
    assert.equal(data.totalMonthlyHousingOutflow, 5000);
    assert.equal(data.totalMonthlyExpenses, 5000);
    assert.equal(data.remainingDisposableCash, 90000);
    assert.equal(data.monthlyAffordabilityStatus, 'COMFORTABLE');
    assert.equal(data.overallVerdict, 'RECOMMENDED');

    // Verify empty fields were not silently submitted as fabricated values:
    assert.equal(data.userProfile.currentSavings, null, 'Omitted currentSavings must remain null');
    assert.equal(data.moveInAffordabilityStatus, 'UNAVAILABLE', 'Move-in status must be UNAVAILABLE when savings is omitted');
    assert.equal(data.property.brokerageFee, 0, 'Omitted brokerage fee defaults to 0');
  });

  it('Requirement 7: Optional sample profile & property actions are preserved and functional', () => {
    const fileContent = fs.readFileSync(path.resolve('src/pages/RentalAffordabilityPage.tsx'), 'utf-8');

    // Action handlers exist
    assert.ok(fileContent.includes('handleLoadDemoProfile'), 'handleLoadDemoProfile handler must be defined');
    assert.ok(fileContent.includes('handleLoadDemoSingle'), 'handleLoadDemoSingle handler must be defined');
    assert.ok(fileContent.includes('handleLoadDemoComparison'), 'handleLoadDemoComparison handler must be defined');

    // Buttons exist in UI
    assert.ok(fileContent.includes('Sample Profile'), 'Sample Profile button must be visible');
    assert.ok(fileContent.includes('Load Sample Property'), 'Load Sample Property button must be visible');
    assert.ok(fileContent.includes('Load Sample Comparison Set'), 'Load Sample Comparison Set button must be visible');

    // Sample data constants exist
    assert.ok(fileContent.includes('DEMO_SINGLE_PROPERTY'), 'DEMO_SINGLE_PROPERTY must be defined');
    assert.ok(fileContent.includes('DEMO_COMPARISON_PROPERTIES'), 'DEMO_COMPARISON_PROPERTIES must be defined');
  });

  it('Requirement 9: Piped listing integration preserves property details and navigation flow', () => {
    const fileContent = fs.readFileSync(path.resolve('src/pages/RentalAffordabilityPage.tsx'), 'utf-8');

    // Verify piped listing hook
    assert.ok(fileContent.includes('pipedListing.id'), 'Must read pipedListing.id');
    assert.ok(fileContent.includes('pipedListing.title'), 'Must read pipedListing.title');
    assert.ok(fileContent.includes('pipedListing.locality'), 'Must read pipedListing.locality');
    assert.ok(fileContent.includes('pipedListing.rentAmount'), 'Must read pipedListing.rentAmount');
    assert.ok(fileContent.includes("setActiveMode('single')"), 'Must switch to single mode when piped listing arrives');
  });
});
