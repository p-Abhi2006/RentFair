import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const rootDir = path.resolve(__dirname, '..');

test('Stage 5 — Explore Rentals & Overview Enhancements Verification Suite', async (t) => {
  const rentalCardPath = path.join(rootDir, 'src', 'components', 'listings', 'RentalCard.tsx');
  const listingModalPath = path.join(rootDir, 'src', 'components', 'listings', 'ListingModal.tsx');
  const searchPanelPath = path.join(rootDir, 'src', 'components', 'search', 'SearchPanel.tsx');
  const heroSectionPath = path.join(rootDir, 'src', 'components', 'landing', 'HeroSection.tsx');
  const overviewPagePath = path.join(rootDir, 'src', 'pages', 'OverviewPage.tsx');
  const exploreRentalsPagePath = path.join(rootDir, 'src', 'pages', 'ExploreRentalsPage.tsx');
  const appPath = path.join(rootDir, 'src', 'App.tsx');

  const rentalCardContent = fs.readFileSync(rentalCardPath, 'utf-8');
  const listingModalContent = fs.readFileSync(listingModalPath, 'utf-8');
  const searchPanelContent = fs.readFileSync(searchPanelPath, 'utf-8');
  const heroSectionContent = fs.readFileSync(heroSectionPath, 'utf-8');
  const overviewPageContent = fs.readFileSync(overviewPagePath, 'utf-8');
  const exploreRentalsPageContent = fs.readFileSync(exploreRentalsPagePath, 'utf-8');
  const appContent = fs.readFileSync(appPath, 'utf-8');

  await t.test('Requirement 1: RentalCard Face - No External Links or Source Platform Badges', () => {
    // 1. Must NOT contain <a href={listing.sourceUrl} ...>
    assert.doesNotMatch(
      rentalCardContent,
      /<a[\s\S]*?href=\{listing\.sourceUrl\}/,
      'RentalCard face must not contain external link to source URL'
    );

    // 2. Must NOT contain passive sourcePlatform pill on card face
    assert.doesNotMatch(
      rentalCardContent,
      /listing\.sourcePlatform/,
      'RentalCard face must not display passive source platform pill'
    );

    // 3. Must use "similar rentals" instead of "comps"
    assert.match(
      rentalCardContent,
      /similar rentals/,
      'RentalCard must refer to "similar rentals" instead of "comps"'
    );
    assert.doesNotMatch(
      rentalCardContent,
      /\{listing\.comparableCount\}\s*comps/,
      'RentalCard must not use the abbreviation "comps"'
    );
  });

  await t.test('Requirement 2: Advertised Rent vs Estimated Outflow - No Fabricated Charges', () => {
    // 1. RentalCard must clearly label Advertised Base Rent
    assert.match(
      rentalCardContent,
      /Advertised Base Rent/,
      'RentalCard must clearly label "Advertised Base Rent"'
    );

    // 2. RentalCard must display disclosure when rent is available without inventing amounts
    assert.match(
      rentalCardContent,
      /Additional monthly costs not fully available/,
      'RentalCard must display "Additional monthly costs not fully available"'
    );

    // 3. Neither RentalCard nor ListingModal may add arbitrary 3500 maintenance or 2500 utilities
    assert.doesNotMatch(
      rentalCardContent,
      /3500|2500|6000/,
      'RentalCard must not contain hardcoded maintenance or utility charges'
    );
    assert.doesNotMatch(
      listingModalContent,
      /estimatedMaintenance\s*=\s*3500/,
      'ListingModal must not define hardcoded estimatedMaintenance = 3500'
    );
    assert.doesNotMatch(
      listingModalContent,
      /estimatedUtilities\s*=\s*2500/,
      'ListingModal must not define hardcoded estimatedUtilities = 2500'
    );

    // 4. ListingModal must state additional monthly costs are unconfirmed and show clear disclosure
    assert.match(
      listingModalContent,
      /Additional monthly costs not fully available/,
      'ListingModal must state additional monthly costs not fully available'
    );
    assert.match(
      listingModalContent,
      /Unconfirmed in Source/,
      'ListingModal must mark unconfirmed outflow status'
    );
  });

  await t.test('Requirement 3: ListingModal Keeps Safe External Link and Full Disclosures', () => {
    // 1. External link exists inside modal with safe target and rel attributes
    assert.match(
      listingModalContent,
      /<a[\s\S]*?href=\{listing\.sourceUrl\}[\s\S]*?target="_blank"[\s\S]*?rel="noopener noreferrer"/,
      'ListingModal must keep external link with target="_blank" rel="noopener noreferrer"'
    );

    // 2. Modal states source platform information inside details
    assert.match(
      listingModalContent,
      /listing\.sourcePlatform/,
      'ListingModal must disclose source platform'
    );
  });

  await t.test('Requirement 4: Favourite Localities - Start Empty, Persist, and Sync', () => {
    // 1. Storage key must be rentfair_favorite_localities
    assert.match(
      appContent,
      /FAVORITES_STORAGE_KEY\s*=\s*['"]rentfair_favorite_localities['"]/,
      'App.tsx must use storage key rentfair_favorite_localities'
    );

    // 2. Default state must be empty array [] (no hardcoded Bangalore localities)
    assert.match(
      appContent,
      /loadStoredFavorites\s*=\s*\(\):\s*string\[\][\s\S]*?if\s*\(!raw\)\s*return\s*\[\];/,
      'loadStoredFavorites must default to empty array []'
    );

    // 3. SearchPanel must render empty prompt when no favourites
    assert.match(
      searchPanelContent,
      /Star frequently searched localities to quick-search them anytime/,
      'SearchPanel must display prompt when favoriteLocalities is empty'
    );

    // 4. SearchPanel must provide toggle star button
    assert.match(
      searchPanelContent,
      /onToggleFavoriteLocality/,
      'SearchPanel must accept onToggleFavoriteLocality'
    );

    // 5. OverviewPage and ExploreRentalsPage must accept and pass favoriteLocalities
    assert.match(
      overviewPageContent,
      /favoriteLocalities/,
      'OverviewPage must accept favoriteLocalities'
    );
    assert.match(
      exploreRentalsPageContent,
      /favoriteLocalities/,
      'ExploreRentalsPage must accept favoriteLocalities'
    );
  });

  await t.test('Requirement 5: HeroSection - No Hardcoded Count Fallback', () => {
    // 1. HeroSection must not have `?? 7`
    assert.doesNotMatch(
      heroSectionContent,
      /\?\?\s*7/,
      'HeroSection must not contain hardcoded ?? 7 fallback'
    );

    // 2. Must handle pending query count safely
    assert.match(
      heroSectionContent,
      /Sample count pending query/,
      'HeroSection must display fallback message when count is null'
    );
  });

  await t.test('Requirement 6: ExploreRentalsPage - Switch to Live Search & Unassessed Filter', () => {
    // 1. Explore page must have "Switch to Live Search" in demo mode
    assert.match(
      exploreRentalsPageContent,
      /Switch to Live Search/,
      'ExploreRentalsPage must provide "Switch to Live Search" action button'
    );

    // 2. Explore page must have "Unassessed" category filter
    assert.match(
      exploreRentalsPageContent,
      /UNASSESSED/,
      'ExploreRentalsPage must support UNASSESSED category filter'
    );
    assert.match(
      exploreRentalsPageContent,
      /Unassessed\s*<\/button>/,
      'ExploreRentalsPage must render "Unassessed" filter button'
    );
  });
});
