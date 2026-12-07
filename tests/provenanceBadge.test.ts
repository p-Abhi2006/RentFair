import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { resolveProvenanceBadge } from '../src/utils/provenanceBadge.ts';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const rootDir = path.resolve(__dirname, '..');

describe('FinancialProvenanceBadge Resolution & Defensive Guard Suite', () => {
  it('1. GEMINI_AI + backend-supplied gemini-3.8-flash displays GEMINI 3.8 FLASH', () => {
    const badge = resolveProvenanceBadge('GEMINI_AI', 'gemini-3.8-flash');
    assert.equal(badge.isGemini, true);
    assert.equal(badge.label, 'GEMINI 3.8 FLASH');
  });

  it('2. GEMINI_AI with missing/null/empty modelName displays neutral GEMINI AI label', () => {
    for (const missing of [undefined, null, '']) {
      const badge = resolveProvenanceBadge('GEMINI_AI', missing);
      assert.equal(badge.isGemini, true);
      assert.equal(badge.label, 'GEMINI AI');
    }
  });

  it('3. RULE_BASED_FALLBACK displays RULE-BASED FALLBACK', () => {
    const badge = resolveProvenanceBadge(
      'RULE_BASED_FALLBACK',
      'RentFair Deterministic Rules Engine v2.0'
    );
    assert.equal(badge.isGemini, false);
    assert.equal(badge.label, 'RULE-BASED FALLBACK');
  });

  it('4. Fallback never displays a Gemini label even if unexpected gemini modelName is supplied', () => {
    const badge = resolveProvenanceBadge('RULE_BASED_FALLBACK', 'gemini-3.8-flash');
    assert.equal(badge.isGemini, false);
    assert.equal(badge.label, 'RULE-BASED FALLBACK');
  });

  it('5. Unknown provenance never displays a Gemini badge even when modelName resembles Gemini', () => {
    for (const unknown of ['UNKNOWN', '', null, undefined, 'OPENAI']) {
      const badge = resolveProvenanceBadge(unknown, 'gemini-3.8-flash');
      assert.equal(badge.isGemini, false);
      assert.equal(badge.label, 'RULE-BASED FALLBACK');
    }
  });

  it('6. Whitespace-only and arbitrary non-Gemini model names are handled safely', () => {
    const whitespaceBadge = resolveProvenanceBadge('GEMINI_AI', '   \t\n  ');
    assert.equal(whitespaceBadge.isGemini, true);
    assert.equal(whitespaceBadge.label, 'GEMINI AI');

    const arbitraryBadge = resolveProvenanceBadge('GEMINI_AI', 'custom-unverified-model');
    assert.equal(arbitraryBadge.isGemini, true);
    assert.equal(arbitraryBadge.label, 'GEMINI AI');
  });

  it('Component does not hardcode gemini-3.8-flash and delegates to resolveProvenanceBadge', () => {
    const badgeComponent = fs.readFileSync(
      path.join(rootDir, 'src', 'components', 'finance', 'FinancialProvenanceBadge.tsx'),
      'utf-8'
    );
    assert.equal(
      badgeComponent.includes('gemini-3.8-flash'),
      false,
      'FinancialProvenanceBadge must not hardcode gemini-3.8-flash'
    );
    assert.match(badgeComponent, /resolveProvenanceBadge\(provenance,\s*modelName\)/);
  });
});
