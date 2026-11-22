import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const rootDir = path.resolve(__dirname, '..');

test('Fairness / Market Price Alignment Dynamic Color Verification Suite', async (t) => {
  const formattersPath = path.join(rootDir, 'src', 'utils', 'formatters.ts');
  const rentalCardPath = path.join(rootDir, 'src', 'components', 'listings', 'RentalCard.tsx');
  const gaugePath = path.join(rootDir, 'src', 'components', 'common', 'FairnessScoreGauge.tsx');
  const modalPath = path.join(rootDir, 'src', 'components', 'listings', 'ListingModal.tsx');
  const badgePath = path.join(rootDir, 'src', 'components', 'common', 'FairnessBadge.tsx');

  const formattersContent = fs.readFileSync(formattersPath, 'utf-8');
  const rentalCardContent = fs.readFileSync(rentalCardPath, 'utf-8');
  const gaugeContent = fs.readFileSync(gaugePath, 'utf-8');
  const modalContent = fs.readFileSync(modalPath, 'utf-8');
  const badgeContent = fs.readFileSync(badgePath, 'utf-8');

  await t.test('Requirement 1: Category-to-Color Mapping for All Five Categories', async (ct) => {
    // 1. Significantly Below Typical -> Emerald
    assert.match(
      formattersContent,
      /case 'SIGNIFICANTLY_BELOW_TYPICAL':[\s\S]*?badgeBg:\s*'bg-emerald-950\/80'[\s\S]*?text-emerald-300[\s\S]*?#10b981/,
      'Significantly Below Typical must map to emerald colors'
    );

    // 2. Below Typical -> Teal
    assert.match(
      formattersContent,
      /case 'BELOW_TYPICAL':[\s\S]*?badgeBg:\s*'bg-teal-950\/80'[\s\S]*?text-teal-300[\s\S]*?#14b8a6/,
      'Below Typical must map to teal colors'
    );

    // 3. Near Typical / Fair -> Sky
    assert.match(
      formattersContent,
      /case 'FAIR':[\s\S]*?badgeBg:\s*'bg-sky-950\/80'[\s\S]*?text-sky-300[\s\S]*?#38bdf8/,
      'Near Typical must map to sky colors'
    );

    // 4. Above Typical -> Amber
    assert.match(
      formattersContent,
      /case 'ABOVE_TYPICAL':[\s\S]*?badgeBg:\s*'bg-amber-950\/80'[\s\S]*?text-amber-300[\s\S]*?#f59e0b/,
      'Above Typical must map to amber colors'
    );

    // 5. Significantly Above Typical -> Rose
    assert.match(
      formattersContent,
      /case 'SIGNIFICANTLY_ABOVE_TYPICAL':[\s\S]*?badgeBg:\s*'bg-rose-950\/80'[\s\S]*?text-rose-300[\s\S]*?#f43f5e/,
      'Significantly Above Typical must map to rose colors'
    );
  });

  await t.test('Requirement 2: RentalCard Dynamic Score Digits, Rupee Diff, and Category Hover', () => {
    // 1. Score number must use catStyles.badgeText (not hardcoded text-white)
    assert.match(
      rentalCardContent,
      /span className=\{`text-lg font-bold tabular-nums \$\{catStyles\.badgeText\}`\}[\s\S]*?\{listing\.fairnessScore\}/,
      'RentalCard score digits must use catStyles.badgeText'
    );
    assert.doesNotMatch(
      rentalCardContent,
      /span className="text-lg font-bold tabular-nums text-white">[\s\S]*?\{listing\.fairnessScore\}/,
      'RentalCard must not hardcode score digits to text-white'
    );

    // 2. Rupee difference annotation must use catStyles.badgeText
    assert.match(
      rentalCardContent,
      /span className=\{`\$\{catStyles\.badgeText\} font-medium tabular-nums`\}[\s\S]*?\{rupeeDiff\.text\}/,
      'Rupee difference text must use category dynamic badgeText'
    );

    // 3. Card hover border must be dynamic (not hardcoded teal for all listings)
    assert.match(
      rentalCardContent,
      /\$\{catStyles\.cardHoverBorder\}/,
      'RentalCard article must apply catStyles.cardHoverBorder'
    );
    assert.doesNotMatch(
      rentalCardContent,
      /hover:border-teal-500\/50 hover:bg-rf-surface-elevated\/90/,
      'RentalCard must not hardcode universal teal hover border'
    );
  });

  await t.test('Requirement 3: FairnessScoreGauge Dynamic Center Number & Score 0 Handling', () => {
    // 1. Center score number must use details.badgeText (not hardcoded text-white)
    assert.match(
      gaugeContent,
      /isAssessed \? details\.badgeText : 'text-slate-400'/,
      'Center score readout must dynamically apply details.badgeText when assessed'
    );

    // 2. Score = 0 must retain visible baseline cap without collapsing to zero pixels
    assert.match(
      gaugeContent,
      /validScore === 0[\s\S]*?arcLength - 0\.5/,
      'FairnessScoreGauge must preserve a minimum baseline accent for score = 0'
    );
  });

  await t.test('Requirement 4: ListingModal Dynamic Gauge Container Styling', () => {
    // Modal gauge container must apply catStyles.badgeBg and catStyles.badgeBorder
    assert.match(
      modalContent,
      /isAssessed \? `\$\{catStyles\.badgeBg\} \$\{catStyles\.badgeBorder\}` : 'bg-rf-surface border-rf-border'/,
      'ListingModal gauge container must dynamically apply category background and border'
    );
  });

  await t.test('Requirement 5: FairnessBadge Dynamic Score Digits', () => {
    // Badge score digits must also reflect details.badgeText
    assert.match(
      badgeContent,
      /\$\{details\.badgeText\}[\s\S]*?\{fairnessScore\}\/100/,
      'FairnessBadge score text must use details.badgeText'
    );
  });
});
