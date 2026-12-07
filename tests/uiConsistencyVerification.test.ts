import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const rootDir = path.resolve(__dirname, '..');

test('UI Consistency & Modal Action Wiring Verification Suite', async (t) => {
  const aboutContent = fs.readFileSync(path.join(rootDir, 'src', 'pages', 'AboutPage.tsx'), 'utf-8');
  const footerContent = fs.readFileSync(path.join(rootDir, 'src', 'components', 'layout', 'Footer.tsx'), 'utf-8');
  const comparePageContent = fs.readFileSync(path.join(rootDir, 'src', 'pages', 'ComparePage.tsx'), 'utf-8');
  const savedPageContent = fs.readFileSync(path.join(rootDir, 'src', 'pages', 'SavedPage.tsx'), 'utf-8');
  const appContent = fs.readFileSync(path.join(rootDir, 'src', 'App.tsx'), 'utf-8');

  await t.test('AboutPage accurately represents RentFair 2.0 without contradicting AI or PostgreSQL/Flyway', () => {
    assert.equal(
      aboutContent.includes('without external LLMs'),
      false,
      'AboutPage must not claim the app operates without external LLMs'
    );
    assert.match(aboutContent, /gemini-3\.8-flash|RuleBasedFinancialAdvisorService/);
    assert.match(aboutContent, /PostgreSQL/);
    assert.match(aboutContent, /BigDecimal/);
  });

  await t.test('Footer includes navigation links for Housing Budget, Affordability, and AI Advisor', () => {
    assert.match(footerContent, /onSelectTab\('budget'\)/);
    assert.match(footerContent, /onSelectTab\('affordability'\)/);
    assert.match(footerContent, /onSelectTab\('advisor'\)/);
  });

  await t.test('ComparePage and SavedPage wire ListingModal compare toggle, affordability, and AI advisor actions', () => {
    assert.equal(
      comparePageContent.includes('onToggleCompare={() => {}}'),
      false,
      'ComparePage ListingModal must not have a no-op onToggleCompare handler'
    );
    assert.match(comparePageContent, /onTestAffordability=\{onTestAffordability\}/);
    assert.match(comparePageContent, /onOpenAdvisor=\{onOpenAdvisor\}/);
    assert.match(savedPageContent, /onTestAffordability=\{onTestAffordability\}/);
    assert.match(savedPageContent, /onOpenAdvisor=\{onOpenAdvisor\}/);
    assert.match(appContent, /<ComparePage[\s\S]*?onTestAffordability=\{handleTestAffordability\}[\s\S]*?onOpenAdvisor=\{handleOpenAdvisor\}/);
    assert.match(appContent, /<SavedPage[\s\S]*?onTestAffordability=\{handleTestAffordability\}[\s\S]*?onOpenAdvisor=\{handleOpenAdvisor\}/);
  });
});
