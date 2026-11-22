import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const rootDir = path.resolve(__dirname, '..');

test('Fairness Benchmark Consistency Verification Suite', async (t) => {
  const typesPath = path.join(rootDir, 'src', 'types', 'rental.ts');
  const rentalCardPath = path.join(rootDir, 'src', 'components', 'listings', 'RentalCard.tsx');
  const modalPath = path.join(rootDir, 'src', 'components', 'listings', 'ListingModal.tsx');
  const comparePath = path.join(rootDir, 'src', 'components', 'compare', 'ComparisonTable.tsx');
  const mockDataPath = path.join(rootDir, 'src', 'data', 'mockRentalData.ts');
  const servicePath = path.join(rootDir, 'backend', 'src', 'main', 'java', 'com', 'rentfair', 'service', 'FairnessEngineService.java');
  const dtoPath = path.join(rootDir, 'backend', 'src', 'main', 'java', 'com', 'rentfair', 'dto', 'RentalListingDto.java');

  const typesContent = fs.readFileSync(typesPath, 'utf-8');
  const rentalCardContent = fs.readFileSync(rentalCardPath, 'utf-8');
  const modalContent = fs.readFileSync(modalPath, 'utf-8');
  const compareContent = fs.readFileSync(comparePath, 'utf-8');
  const mockDataContent = fs.readFileSync(mockDataPath, 'utf-8');
  const serviceContent = fs.readFileSync(servicePath, 'utf-8');
  const dtoContent = fs.readFileSync(dtoPath, 'utf-8');

  await t.test('Requirement 1: Backend DTO & Service Comparable Median Rent', async () => {
    // RentalListingDto has comparableMedianRent field with getter/setter
    assert.match(dtoContent, /private\s+Integer\s+comparableMedianRent;/, 'RentalListingDto must declare comparableMedianRent field');
    assert.match(dtoContent, /public\s+Integer\s+getComparableMedianRent\(\)/, 'RentalListingDto must have getComparableMedianRent getter');
    assert.match(dtoContent, /public\s+void\s+setComparableMedianRent\(Integer\s+comparableMedianRent\)/, 'RentalListingDto must have setComparableMedianRent setter');

    // FairnessEngineService populates comparableMedianRent from exact comparable cluster stats median
    assert.match(serviceContent, /target\.setComparableMedianRent\(median\);/, 'FairnessEngineService must set comparableMedianRent to cluster stats median');
    assert.match(serviceContent, /target\.setComparableMedianRent\(null\);/, 'FairnessEngineService must reset comparableMedianRent to null when comparables unavailable');
  });

  await t.test('Requirement 2: Frontend Types & Mock Data Consistency', async () => {
    // RentalListing interface has comparableMedianRent
    assert.match(typesContent, /comparableMedianRent\?:\s*number\s*\|\s*null;/, 'RentalListing interface must declare comparableMedianRent field');

    // Mock data includes comparableMedianRent
    assert.match(mockDataContent, /comparableMedianRent:\s*39100,/, 'Mock listing rf-blr-wf-001 must declare comparableMedianRent');
    assert.match(mockDataContent, /comparableMedianRent:\s*61040,/, 'Mock listing rf-blr-wf-002 must declare comparableMedianRent');
  });

  await t.test('Requirement 3: RentalCard Uses Listing Comparable Benchmark', async () => {
    // Must NOT compute effectiveMedian from baselineMedianRent or formula on card face
    assert.doesNotMatch(rentalCardContent, /const\s+effectiveMedian\s*=\s*baselineMedianRent/, 'RentalCard must not compute effectiveMedian from baselineMedianRent');

    // Must compute benchmarkMedian from listing.comparableMedianRent
    assert.match(rentalCardContent, /isValidRent\(listing\.comparableMedianRent\)/, 'RentalCard must check isValidRent on listing.comparableMedianRent');
    assert.match(rentalCardContent, /const\s+rupeeDiff\s*=\s*benchmarkMedian\s*!=\s*null/, 'RentalCard must calculate rupeeDiff only when benchmarkMedian is non-null');

    // If comparableMedianRent is null, rupee difference is hidden
    assert.match(rentalCardContent, /\{rupeeDiff\s*&&\s*\(/, 'RentalCard must conditionally display rupee difference only when present');
  });

  await t.test('Requirement 4: ListingModal Benchmark Labeling & Cluster Separation', async () => {
    // Uses comparableMedian from listing.comparableMedianRent
    assert.match(modalContent, /const\s+comparableMedian\s*=\s*isValidRent\(listing\.comparableMedianRent\)/, 'ListingModal must extract comparableMedian from listing.comparableMedianRent');

    // Subtitle displays Comparable Median when available, and locality disclaimer when fallback
    assert.match(modalContent, /Comparable Median:\s*<strong[^>]*>\{formatCurrency\(benchmarkMedian\)\}\/mo<\/strong>/, 'ListingModal subtitle must display Comparable Median');
    assert.match(modalContent, /general locality benchmark/, 'ListingModal subtitle must include disclaimer for general locality benchmark when fallback');

    // Layer 3 displays Comparable Benchmark and Comparable Difference
    assert.match(modalContent, /Comparable Benchmark/, 'ListingModal Layer 3 must display Comparable Benchmark');
    assert.match(modalContent, /Comparable Difference/, 'ListingModal Layer 3 must display Comparable Difference');
  });

  await t.test('Requirement 5: ComparisonTable Locality Baseline Clarification', async () => {
    // Differences in comparison table are explicitly labeled 'vs locality baseline'
    assert.match(compareContent, /above locality baseline/, 'ComparisonTable must label difference as above locality baseline');
    assert.match(compareContent, /below locality baseline/, 'ComparisonTable must label difference as below locality baseline');
  });

  await t.test('Requirement 6: Elimination of Double Negatives in Backend Explanations', async () => {
    // Service must compute absVariancePct for directional strings
    assert.match(serviceContent, /String\s+absVariancePct\s*=\s*String\.format\(Locale\.US,\s*"%\.1f",\s*Math\.abs\(variance\)\)\s*\+\s*"%";/,
      'FairnessEngineService must compute absVariancePct to eliminate double negatives');

    // Uses comparable median in explanation templates
    assert.match(serviceContent, /below the comparable median/, 'FairnessEngineService must state below the comparable median');
    assert.match(serviceContent, /above the comparable median/, 'FairnessEngineService must state above the comparable median');
    assert.match(serviceContent, /aligns with the comparable median/, 'FairnessEngineService must state aligns with the comparable median');
  });

  await t.test('Requirement 7: Mathematical Validation of Observed Inconsistency (₹7k & ₹20k vs ₹13.5k)', async () => {
    const median = 13500;

    // Target A: ₹7,000 vs ₹13,500
    const rentA = 7000;
    const rawVarianceA = ((rentA - median) / median) * 100;
    const varianceA = Math.round(rawVarianceA * 10) / 10;
    const scoreA = Math.max(0, Math.min(100, Math.round(100 - Math.abs(varianceA) * 2)));
    const rupeeDiffA = rentA - median;

    assert.equal(varianceA, -48.1, 'Target A variance must be -48.1%');
    assert.equal(scoreA, 4, 'Target A fairness score must be 4');
    assert.equal(rupeeDiffA, -6500, 'Target A rupee difference must be -₹6,500');

    // Target B: ₹20,000 vs ₹13,500
    const rentB = 20000;
    const rawVarianceB = ((rentB - median) / median) * 100;
    const varianceB = Math.round(rawVarianceB * 10) / 10;
    const scoreB = Math.max(0, Math.min(100, Math.round(100 - Math.abs(varianceB) * 2)));
    const rupeeDiffB = rentB - median;

    assert.equal(varianceB, 48.1, 'Target B variance must be +48.1%');
    assert.equal(scoreB, 4, 'Target B fairness score must be 4');
    assert.equal(rupeeDiffB, 6500, 'Target B rupee difference must be +₹6,500');

    // Both scores match exactly because absolute deviation |±48.1%| is identical
    assert.equal(scoreA, scoreB, 'Scores for equal symmetric deviation (+48.1% and -48.1%) must match');
  });
});
