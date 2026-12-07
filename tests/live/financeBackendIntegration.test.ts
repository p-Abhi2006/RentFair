import { describe, it } from 'node:test';
import assert from 'node:assert/strict';

const API_BASE = process.env.RENTFAIR_API_BASE_URL || 'http://localhost:8080';

describe('Live Backend Finance API Integration Suite (requires Spring Boot on port 8080)', () => {
  it('POST /api/v1/finance/budget/calculate computes budget and validates invalid income', async () => {
    const endpoint = `${API_BASE}/api/v1/finance/budget/calculate`;

    const res = await fetch(endpoint, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        monthlyIncome: 95000,
        customHousingRatioPercentage: 30,
      }),
    });

    assert.equal(res.status, 200, `Expected HTTP 200 from ${endpoint}, got ${res.status}`);
    const data = await res.json();
    assert.equal(data.monthlyIncome, 95000);
    assert.equal(data.recommendedHousingBudget, 28500);
    assert.equal(data.budgetHealthStatus, 'HEALTHY');
    assert.ok(Array.isArray(data.tiers) && data.tiers.length >= 3);

    const invalidRes = await fetch(endpoint, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ monthlyIncome: 0 }),
    });
    assert.equal(invalidRes.status, 400, 'Income <= 0 must be rejected with HTTP 400');
  });

  it('POST /api/v1/finance/affordability/evaluate handles minimal inputs without fabricating savings', async () => {
    const endpoint = `${API_BASE}/api/v1/finance/affordability/evaluate`;

    const res = await fetch(endpoint, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        property: {
          propertyTitle: 'Verification 1 BHK',
          locality: 'Whitefield',
          monthlyRent: 5000,
        },
        userProfile: {
          monthlyIncome: 95000,
        },
      }),
    });

    assert.equal(res.status, 200, `Expected HTTP 200 from ${endpoint}, got ${res.status}`);
    const data = await res.json();
    assert.equal(data.totalMonthlyHousingOutflow, 5000);
    assert.equal(data.totalMonthlyExpenses, 5000);
    assert.equal(data.remainingDisposableCash, 90000);
    assert.equal(data.monthlyAffordabilityStatus, 'COMFORTABLE');
    assert.equal(data.overallVerdict, 'RECOMMENDED');
    assert.equal(data.userProfile.currentSavings, null);
    assert.equal(data.moveInAffordabilityStatus, 'UNAVAILABLE');
    assert.equal(data.property.brokerageFee, 0);
  });

  it('POST /api/v1/finance/advisor/diagnose and /api/v1/finance/stress-test work end-to-end', async () => {
    const diagnoseUrl = `${API_BASE}/api/v1/finance/advisor/diagnose`;
    const stressUrl = `${API_BASE}/api/v1/finance/stress-test`;

    const payload = {
      property: {
        propertyId: 'test-wf-prop',
        propertyTitle: 'Whitefield Test Apartment',
        locality: 'Whitefield',
        monthlyRent: 28000,
        securityDeposit: 84000,
        maintenanceCharges: 3500,
      },
      userProfile: {
        monthlyIncome: 95000,
        nonHousingLivingExpenses: 40000,
        monthlySavingsTarget: 25000,
        currentSavings: 220000,
        customHousingRatioPercentage: 30,
      },
    };

    const diagRes = await fetch(diagnoseUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });
    assert.equal(diagRes.status, 200, `Expected HTTP 200 from ${diagnoseUrl}, got ${diagRes.status}`);
    const diagData = await diagRes.json();
    assert.ok(diagData.executiveVerdict);
    assert.ok(diagData.provenance);
    assert.ok(diagData.calculationReferences);

    const stressRes = await fetch(stressUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });
    assert.equal(stressRes.status, 200, `Expected HTTP 200 from ${stressUrl}, got ${stressRes.status}`);
    const stressData = await stressRes.json();
    assert.ok(stressData.baselinePosition);
    assert.ok(stressData.incomeShockScenario);
    assert.ok(stressData.rentEscalationScenario);
    assert.ok(stressData.compoundCrisisScenario);

    const invalidRes = await fetch(diagnoseUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        property: { monthlyRent: 0 },
        userProfile: { monthlyIncome: 0 },
      }),
    });
    assert.equal(invalidRes.status, 400, 'Invalid payload must return HTTP 400');
  });
});
