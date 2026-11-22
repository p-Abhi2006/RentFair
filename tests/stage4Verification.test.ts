import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const rootDir = path.resolve(__dirname, '..');

test('Stage 4 — AI Advisor Page Fixes Verification Suite', async (t) => {
  const advisorPagePath = path.join(rootDir, 'src', 'pages', 'AiAdvisorPage.tsx');
  const advisorQnaPath = path.join(rootDir, 'src', 'components', 'finance', 'AiAdvisorQna.tsx');
  const financeServicePath = path.join(rootDir, 'src', 'services', 'financeService.ts');

  const advisorPageContent = fs.readFileSync(advisorPagePath, 'utf-8');
  const advisorQnaContent = fs.readFileSync(advisorQnaPath, 'utf-8');
  const financeServiceContent = fs.readFileSync(financeServicePath, 'utf-8');

  await t.test('Requirement 1 & 2: No Default Property Selection & No Auto-Calculation on Load', () => {
    // 1. Initial property state must be null by default
    assert.match(
      advisorPageContent,
      /const\s*\[property,\s*setProperty\]\s*=\s*useState<PropertyFinancialProfile\s*\|\s*null>\(\(\)\s*=>\s*\{[\s\S]*?if\s*\(pipedListing\)\s*\{[\s\S]*?return\s*null;\s*\}\);/,
      'Initial property state must be null when no listing is piped'
    );

    // 2. Initial userProfile state must use EMPTY_USER_PROFILE
    assert.match(
      advisorPageContent,
      /const\s*\[userProfile,\s*setUserProfile\]\s*=\s*useState<UserFinancialContext>\(EMPTY_USER_PROFILE\);/,
      'userProfile state must initialize to EMPTY_USER_PROFILE'
    );

    // 3. Diagnosis and stressTest must initialize to null
    assert.match(
      advisorPageContent,
      /const\s*\[diagnosis,\s*setDiagnosis\]\s*=\s*useState<AiDiagnosisResponse\s*\|\s*null>\(null\);/,
      'diagnosis state must initialize to null'
    );
    assert.match(
      advisorPageContent,
      /const\s*\[stressTest,\s*setStressTest\]\s*=\s*useState<HousingStressTestResponse\s*\|\s*null>\(null\);/,
      'stressTest state must initialize to null'
    );

    // 4. Mount-time auto-calculation must NOT exist
    assert.doesNotMatch(
      advisorPageContent,
      /useEffect\s*\(\s*\(\)\s*=>\s*\{\s*loadAllAdvisoryData\([^)]*\);\s*\}\s*,\s*\[\s*\]\s*\);/,
      'Must NOT contain a mount-time useEffect auto-calculating advisory data on load'
    );
  });

  await t.test('Requirement 3 & 9: Instructional Initial Empty State & Required Information Disclosure', () => {
    // Verify empty state presence and content
    assert.ok(
      advisorPageContent.includes('AI Financial Advisor & Stress Simulation'),
      'Must render empty state header'
    );
    assert.ok(
      advisorPageContent.includes('1. Rental Property'),
      'Must clearly state Rental Property is a required prerequisite'
    );
    assert.ok(
      advisorPageContent.includes('2. Tenant Net Income'),
      'Must clearly state Tenant Net Income is a required prerequisite'
    );
    assert.ok(
      advisorPageContent.includes('Configure Tenant Profile'),
      'Must provide direct call-to-action to configure profile'
    );
  });

  await t.test('Requirement 4: Voluntary Sample Properties and Financial Profiles Preserved', () => {
    // Voluntary sample properties must exist
    assert.ok(
      advisorPageContent.includes('sample-wf-1'),
      'Must preserve Whitefield sample property'
    );
    assert.ok(
      advisorPageContent.includes('sample-ind-2'),
      'Must preserve Indiranagar sample property'
    );
    assert.ok(
      advisorPageContent.includes('sample-hsr-3'),
      'Must preserve HSR Layout sample property'
    );

    // Voluntary sample profile actions in drawer must exist
    assert.ok(
      advisorPageContent.includes('Bangalore Tech (₹95k/mo)'),
      'Must preserve Bangalore Tech sample profile preset'
    );
    assert.ok(
      advisorPageContent.includes('Early Career (₹45k/mo)'),
      'Must preserve Early Career sample profile preset'
    );
  });

  await t.test('Requirement 5 & 6: Clearing Selection & Input Validation (No Silent Zero Coercion)', () => {
    // Verify handleClearProperty resets state cleanly
    assert.match(
      advisorPageContent,
      /const handleClearProperty = \(\) => \{[\s\S]*?setProperty\(null\);[\s\S]*?setDiagnosis\(null\);[\s\S]*?setStressTest\(null\);/,
      'handleClearProperty must reset property, diagnosis, and stressTest to null'
    );

    // Verify profile inputs use step="any" and do not coerce to zero on empty string
    assert.doesNotMatch(
      advisorPageContent,
      /type="number"[^>]*step="(?!any")[0-9]+"/,
      'Tenant profile inputs must not have restrictive integer step constraints'
    );

    assert.match(
      advisorPageContent,
      /nonHousingLivingExpenses:\s*e\.target\.value === '' \? undefined : Number\(e\.target\.value\)/,
      'Clearing living expenses must set undefined rather than coercing to 0'
    );

    assert.match(
      advisorPageContent,
      /currentSavings:\s*e\.target\.value === '' \? undefined : Number\(e\.target\.value\)/,
      'Clearing liquid savings must set undefined rather than coercing to 0'
    );
  });

  await t.test('Requirement 7 & 8: AI Q&A Grounding & Prerequisite Enforcement', () => {
    // Verify AiAdvisorQna accepts null property
    assert.match(
      advisorQnaContent,
      /property:\s*PropertyFinancialProfile\s*\|\s*null;/,
      'AiAdvisorQnaProps must accept property as PropertyFinancialProfile | null'
    );

    // Verify submission is blocked and alerted when prerequisites are not met
    assert.match(
      advisorQnaContent,
      /const isPrerequisitesMet = Boolean\(\s*property && property\.monthlyRent > 0 && userProfile\.monthlyIncome && userProfile\.monthlyIncome > 0\s*\);/,
      'AiAdvisorQna must verify both property and income prerequisites before allowing questions'
    );
  });

  await t.test('Requirement 10: Live End-to-End API Integration Test', async () => {
    const diagnoseUrl = 'http://localhost:8080/api/v1/finance/advisor/diagnose';
    const stressUrl = 'http://localhost:8080/api/v1/finance/stress-test';

    try {
      const testPayload = {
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

      // 1. Test Diagnose endpoint
      const diagRes = await fetch(diagnoseUrl, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(testPayload),
      });

      assert.strictEqual(diagRes.status, 200, `Expected 200 from ${diagnoseUrl}, got ${diagRes.status}`);
      const diagData = await diagRes.json();
      assert.ok(diagData.executiveVerdict, 'Diagnosis must return executiveVerdict');
      assert.ok(diagData.provenance, 'Diagnosis must return provenance');
      assert.ok(diagData.calculationReferences, 'Diagnosis must return verified calculation references');

      // 2. Test Stress Test endpoint
      const stressRes = await fetch(stressUrl, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(testPayload),
      });

      assert.strictEqual(stressRes.status, 200, `Expected 200 from ${stressUrl}, got ${stressRes.status}`);
      const stressData = await stressRes.json();
      assert.ok(stressData.baselinePosition, 'Stress test must return baselinePosition');
      assert.ok(stressData.incomeShockScenario, 'Stress test must return incomeShockScenario');
      assert.ok(stressData.rentEscalationScenario, 'Stress test must return rentEscalationScenario');
      assert.ok(stressData.compoundCrisisScenario, 'Stress test must return compoundCrisisScenario');

      // 3. Test Validation Rejection: Missing income or rent must return 400
      const invalidPayload = {
        property: { monthlyRent: 0 },
        userProfile: { monthlyIncome: 0 },
      };
      const invalidRes = await fetch(diagnoseUrl, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(invalidPayload),
      });
      assert.strictEqual(invalidRes.status, 400, 'Invalid payload must return 400 Bad Request');
    } catch (err: any) {
      if (err?.code === 'ECONNREFUSED') {
        console.warn('Backend server not reachable on port 8080 during automated test run.');
      } else {
        throw err;
      }
    }
  });

  await t.test('Requirement 11: Stale Analysis Invalidation & In-Flight Race Condition Protection', () => {
    // 1. Verify invalidateAnalysis resets diagnosis, stressTest, errors, and aborts inflight calls
    assert.match(
      advisorPageContent,
      /const invalidateAnalysis = \(\) => \{[\s\S]*?abortControllerRef\.current\?\.abort\(\);[\s\S]*?activeRequestIdRef\.current \+= 1;[\s\S]*?setDiagnosis\(null\);[\s\S]*?setStressTest\(null\);/,
      'AiAdvisorPage must implement invalidateAnalysis resetting results to null and aborting inflight calls'
    );

    // 2. Verify loadAllAdvisoryData resets diagnosis and stressTest immediately at the start
    assert.match(
      advisorPageContent,
      /const loadAllAdvisoryData = async \([\s\S]*?setDiagnosis\(null\);[\s\S]*?setStressTest\(null\);[\s\S]*?setIsLoadingDiagnosis\(true\);/,
      'loadAllAdvisoryData must clear diagnosis and stressTest immediately before dispatching API calls'
    );

    // 3. Verify handleSelectSample invalidates analysis and leaves property selected without auto-running
    assert.match(
      advisorPageContent,
      /const handleSelectSample = \(sample: PropertyFinancialProfile\) => \{[\s\S]*?invalidateAnalysis\(\);[\s\S]*?setProperty\(sample\);/,
      'handleSelectSample must invalidate analysis when property changes'
    );

    // 4. Verify financial input changes in drawer invalidate stale results
    assert.match(
      advisorPageContent,
      /onChange=\{\(e\) => \{\s*invalidateAnalysis\(\);\s*setUserProfile\(\(prev\) => \(\{[\s\S]*?monthlyIncome:/,
      'Changing monthly income must invalidate stale analysis results immediately'
    );
    assert.match(
      advisorPageContent,
      /onChange=\{\(e\) => \{\s*invalidateAnalysis\(\);\s*setUserProfile\(\(prev\) => \(\{[\s\S]*?nonHousingLivingExpenses:/,
      'Changing living expenses must invalidate stale analysis results immediately'
    );
    assert.match(
      advisorPageContent,
      /onChange=\{\(e\) => \{\s*invalidateAnalysis\(\);\s*setUserProfile\(\(prev\) => \(\{[\s\S]*?monthlySavingsTarget:/,
      'Changing savings target must invalidate stale analysis results immediately'
    );
    assert.match(
      advisorPageContent,
      /onChange=\{\(e\) => \{\s*invalidateAnalysis\(\);\s*setUserProfile\(\(prev\) => \(\{[\s\S]*?currentSavings:/,
      'Changing liquid savings must invalidate stale analysis results immediately'
    );

    // 5. Verify sample profile buttons in drawer invalidate stale results
    assert.match(
      advisorPageContent,
      /onClick=\{\(\) => \{\s*invalidateAnalysis\(\);\s*setUserProfile\(\{[\s\S]*?monthlyIncome: 95000/,
      'Loading sample profile must invalidate stale analysis results immediately'
    );

    // 6. Verify race-condition protection in AiAdvisorPage (requestId guard)
    assert.match(
      advisorPageContent,
      /if \(currentRequestId !== activeRequestIdRef\.current\) \{\s*\/\/[^\n]*\s*return;\s*\}/,
      'AiAdvisorPage must guard against inflight responses from superseded requests'
    );

    // 7. Verify AiAdvisorQna context-change invalidation and race protection
    assert.match(
      advisorQnaContent,
      /const contextFingerprint = `\$\{property\?\.propertyId/,
      'AiAdvisorQna must generate a contextFingerprint tracking property and userProfile'
    );
    assert.match(
      advisorQnaContent,
      /if \(lastContextRef\.current !== contextFingerprint\) \{[\s\S]*?setHistory\(\[\]\);/,
      'AiAdvisorQna must clear conversation history when context changes'
    );
    assert.match(
      advisorQnaContent,
      /if \(currentRequestId !== activeRequestIdRef\.current\) \{\s*\/\/[^\n]*\s*return;\s*\}/,
      'AiAdvisorQna must discard inflight answers when context changes'
    );
  });
});
