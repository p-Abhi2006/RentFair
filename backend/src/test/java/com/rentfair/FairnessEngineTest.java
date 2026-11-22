package com.rentfair;

import com.rentfair.dto.RentalListingDto;
import com.rentfair.service.FairnessEngineService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FairnessEngineTest {

    private FairnessEngineService engine;

    @BeforeEach
    void setUp() {
        engine = new FairnessEngineService();
    }

    private RentalListingDto createListing(String id, String locality, int rent, Integer bhk,
                                          String propertyType, Integer area, String url) {
        RentalListingDto dto = new RentalListingDto();
        dto.setId(id);
        dto.setTitle("Rental in " + locality);
        dto.setLocality(locality);
        dto.setRentAmount(rent);
        dto.setBhk(bhk);
        dto.setPropertyType(propertyType);
        dto.setCarpetAreaSqft(area);
        dto.setSourceUrl(url);
        dto.setFurnishing("SEMI_FURNISHED");
        dto.setBathrooms(2);
        return dto;
    }

    @Test
    void testTargetExclusionFromComparableSet() {
        RentalListingDto target = createListing("target-1", "Whitefield", 30000, 2, "APARTMENT", 1000, "https://example.com/target");

        // Candidates include target itself (by ID, by reference, and by URL) and other properties
        RentalListingDto duplicateById = createListing("target-1", "Whitefield", 30000, 2, "APARTMENT", 1000, "https://example.com/other-url");
        RentalListingDto duplicateByUrl = createListing("other-id", "Whitefield", 30000, 2, "APARTMENT", 1000, "https://example.com/target");
        RentalListingDto validComp1 = createListing("comp-1", "Whitefield", 28000, 2, "APARTMENT", 1050, "https://example.com/comp1");
        RentalListingDto validComp2 = createListing("comp-2", "Whitefield", 32000, 2, "APARTMENT", 980, "https://example.com/comp2");
        RentalListingDto validComp3 = createListing("comp-3", "Whitefield", 30000, 2, "APARTMENT", 1020, "https://example.com/comp3");

        List<RentalListingDto> all = List.of(target, duplicateById, duplicateByUrl, validComp1, validComp2, validComp3);

        List<RentalListingDto> selected = engine.selectComparables(target, all);

        assertEquals(3, selected.size(), "Target and duplicate ID/URL variants must be excluded from comparables");
        for (RentalListingDto comp : selected) {
            assertNotEquals("target-1", comp.getId());
            assertNotEquals("https://example.com/target", comp.getSourceUrl());
        }

        // Full evaluation check
        engine.evaluateListing(target, all);
        assertEquals(3, target.getComparableCount());
        // Median of 28k, 30k, 32k is 30,000.
        // If target was incorrectly included 4 times, calculations would be polluted.
        assertEquals(0.0, target.getVariancePercentage(), "Target at 30k vs median 30k must be 0% variance");
        assertEquals("FAIR", target.getFairnessCategory());
    }

    @Test
    void testMedianCalculationOddAndEven() {
        // Odd count: 20k, 25k, 30k -> 25k
        List<RentalListingDto> oddList = List.of(
                createListing("1", "Koramangala", 20000, 2, "APARTMENT", 1000, "u1"),
                createListing("2", "Koramangala", 25000, 2, "APARTMENT", 1000, "u2"),
                createListing("3", "Koramangala", 30000, 2, "APARTMENT", 1000, "u3")
        );
        FairnessEngineService.BaselineStats oddStats = engine.computeBaselineStats(oddList, 1);
        assertEquals(25000, oddStats.getMedianRent());
        assertEquals(25000, oddStats.getAverageRent());

        // Even count: 20k, 25k, 30k, 35k -> (25k + 30k) / 2 = 27,500
        List<RentalListingDto> evenList = List.of(
                createListing("1", "Koramangala", 20000, 2, "APARTMENT", 1000, "u1"),
                createListing("2", "Koramangala", 25000, 2, "APARTMENT", 1000, "u2"),
                createListing("3", "Koramangala", 30000, 2, "APARTMENT", 1000, "u3"),
                createListing("4", "Koramangala", 35000, 2, "APARTMENT", 1000, "u4")
        );
        FairnessEngineService.BaselineStats evenStats = engine.computeBaselineStats(evenList, 1);
        assertEquals(27500, evenStats.getMedianRent());
        assertEquals(27500, evenStats.getAverageRent());
    }

    @Test
    void testQuartilesAndIqrCalculation() {
        // 8 sorted values: [20k, 22k, 24k, 26k, 28k, 30k, 32k, 34k]
        // Lower half: [20k, 22k, 24k, 26k] -> Q1 = (22k + 24k)/2 = 23,000
        // Upper half: [28k, 30k, 32k, 34k] -> Q3 = (30k + 32k)/2 = 31,000
        // IQR = 31,000 - 23,000 = 8,000
        // minTypical = 23,000 - 1.5 * 8,000 = 11,000
        // maxTypical = 31,000 + 1.5 * 8,000 = 43,000
        List<RentalListingDto> listings = new ArrayList<>();
        int[] rents = {20000, 22000, 24000, 26000, 28000, 30000, 32000, 34000};
        for (int i = 0; i < rents.length; i++) {
            listings.add(createListing("c-" + i, "Indiranagar", rents[i], 2, "APARTMENT", 1000, "u" + i));
        }

        FairnessEngineService.BaselineStats stats = engine.computeBaselineStats(listings, 1);

        assertEquals(27000, stats.getMedianRent()); // (26k + 28k) / 2
        assertEquals(23000, stats.getQ1());
        assertEquals(31000, stats.getQ3());
        assertEquals(8000, stats.getIqr());
        assertEquals(11000, stats.getMinTypical());
        assertEquals(43000, stats.getMaxTypical());
    }

    @Test
    void testIqrOutlierVsMarketPositionPrecedence() {
        // Build market baseline: [20k, 22k, 24k, 26k, 28k, 30k, 32k, 34k]
        // median = 27k, minTypical = 11k, maxTypical = 43k
        List<RentalListingDto> comparables = new ArrayList<>();
        int[] rents = {20000, 22000, 24000, 26000, 28000, 30000, 32000, 34000};
        for (int i = 0; i < rents.length; i++) {
            comparables.add(createListing("c-" + i, "Indiranagar", rents[i], 2, "APARTMENT", 1000, "u" + i));
        }

        // 1. Statistical Upper Outlier: Rent 48,000 (> 43,000)
        RentalListingDto upperOutlier = createListing("outlier-up", "Indiranagar", 48000, 2, "APARTMENT", 1000, "out-u");
        engine.evaluateListing(upperOutlier, comparables);
        assertTrue(upperOutlier.getIsStatisticalOutlier(), "Rent 48k exceeds maxTypical 43k and must be flagged as statistical outlier");
        assertEquals("SIGNIFICANTLY_ABOVE_TYPICAL", upperOutlier.getFairnessCategory());
        assertTrue(upperOutlier.getFairnessExplanation().contains("statistical upper outlier"));

        // 2. Statistical Lower Outlier: Rent 9,000 (< 11,000)
        RentalListingDto lowerOutlier = createListing("outlier-low", "Indiranagar", 9000, 2, "APARTMENT", 1000, "out-l");
        engine.evaluateListing(lowerOutlier, comparables);
        assertTrue(lowerOutlier.getIsStatisticalOutlier(), "Rent 9k below minTypical 11k and must be flagged as statistical outlier");
        assertEquals("SIGNIFICANTLY_BELOW_TYPICAL", lowerOutlier.getFairnessCategory());
        assertTrue(lowerOutlier.getFairnessExplanation().contains("statistical lower outlier"));

        // 3. In-Fence, Fair Listing: Rent 27,000 (median 27k, variance 0.0%)
        RentalListingDto fairListing = createListing("fair-1", "Indiranagar", 27000, 2, "APARTMENT", 1000, "f1");
        engine.evaluateListing(fairListing, comparables);
        assertFalse(fairListing.getIsStatisticalOutlier(), "In-fence listing must not be marked as an IQR outlier");
        assertEquals("FAIR", fairListing.getFairnessCategory());
        assertEquals(0.0, fairListing.getVariancePercentage());
        assertEquals(100, fairListing.getFairnessScore());

        // 4. In-Fence, Above Typical: Rent 32,000 (variance +18.5%, <= 43,000)
        RentalListingDto aboveTypical = createListing("above-1", "Indiranagar", 32000, 2, "APARTMENT", 1000, "a1");
        engine.evaluateListing(aboveTypical, comparables);
        assertFalse(aboveTypical.getIsStatisticalOutlier());
        assertEquals("ABOVE_TYPICAL", aboveTypical.getFairnessCategory());
        assertEquals(18.5, aboveTypical.getVariancePercentage());

        // 5. In-Fence, Below Typical: Rent 22,000 (variance -18.5%, >= 11,000)
        RentalListingDto belowTypical = createListing("below-1", "Indiranagar", 22000, 2, "APARTMENT", 1000, "b1");
        engine.evaluateListing(belowTypical, comparables);
        assertFalse(belowTypical.getIsStatisticalOutlier());
        assertEquals("BELOW_TYPICAL", belowTypical.getFairnessCategory());
        assertEquals(-18.5, belowTypical.getVariancePercentage());

        // 6. In-Fence, Substantial Premium (> 25% over median): Rent 35,000 (variance +29.6%, but inside 43k fence)
        RentalListingDto highPremiumInFence = createListing("prem-1", "Indiranagar", 35000, 2, "APARTMENT", 1000, "p1");
        engine.evaluateListing(highPremiumInFence, comparables);
        assertFalse(highPremiumInFence.getIsStatisticalOutlier(), "Inside fence must not be flagged as IQR outlier");
        assertEquals("SIGNIFICANTLY_ABOVE_TYPICAL", highPremiumInFence.getFairnessCategory(), "Variance > 25% is categorized as SIGNIFICANTLY_ABOVE_TYPICAL");
    }

    @Test
    void testFairnessScoreFormula() {
        assertEquals(100, engine.calculateFairnessScore(0.0));
        assertEquals(80, engine.calculateFairnessScore(10.0));
        assertEquals(80, engine.calculateFairnessScore(-10.0));
        assertEquals(58, engine.calculateFairnessScore(20.8));
        assertEquals(50, engine.calculateFairnessScore(25.0));
        assertEquals(50, engine.calculateFairnessScore(-25.0));
        assertEquals(0, engine.calculateFairnessScore(50.0));
        assertEquals(0, engine.calculateFairnessScore(-50.0));
        assertEquals(0, engine.calculateFairnessScore(75.0));
        assertEquals(0, engine.calculateFairnessScore(-100.0));
        assertNull(engine.calculateFairnessScore(null));
        assertNull(engine.calculateFairnessScore(Double.NaN), "NaN variance must return null, never 0");
        assertNull(engine.calculateFairnessScore(Double.POSITIVE_INFINITY), "Infinity variance must return null, never 0");
        assertNull(engine.calculateFairnessScore(Double.NEGATIVE_INFINITY), "-Infinity variance must return null, never 0");
    }

    @Test
    void testScoreAndClassificationAgreement() {
        // Wide IQR baseline so in-fence variance thresholds can be tested cleanly:
        // [20k, 25k, 30k, 35k, 40k, 45k, 50k, 60k] -> median = 37,500;
        // Better: exact median 40,000 with wide fences:
        // [16k, 24k, 32k, 40k, 40k, 48k, 56k, 64k] -> median = 40,000, Q1 = 28,000, Q3 = 52,000, IQR = 24,000
        // minTypical = max(0, 28k - 36k) = 0, maxTypical = 52k + 36k = 88,000
        List<RentalListingDto> widePool = List.of(
                createListing("w1", "Indiranagar", 16000, 2, "APARTMENT", 1000, "wu1"),
                createListing("w2", "Indiranagar", 24000, 2, "APARTMENT", 1000, "wu2"),
                createListing("w3", "Indiranagar", 32000, 2, "APARTMENT", 1000, "wu3"),
                createListing("w4", "Indiranagar", 40000, 2, "APARTMENT", 1000, "wu4"),
                createListing("w5", "Indiranagar", 40000, 2, "APARTMENT", 1000, "wu5"),
                createListing("w6", "Indiranagar", 48000, 2, "APARTMENT", 1000, "wu6"),
                createListing("w7", "Indiranagar", 56000, 2, "APARTMENT", 1000, "wu7"),
                createListing("w8", "Indiranagar", 64000, 2, "APARTMENT", 1000, "wu8")
        );

        // -50% -> score 0, SIGNIFICANTLY_BELOW_TYPICAL (NOT FAIR, NOT ABOVE_TYPICAL)
        RentalListingDto neg50 = createListing("t-n50", "Indiranagar", 20000, 2, "APARTMENT", 1000, "tn50");
        engine.evaluateListing(neg50, widePool);
        assertEquals(-50.0, neg50.getVariancePercentage());
        assertEquals(0, neg50.getFairnessScore());
        assertEquals("SIGNIFICANTLY_BELOW_TYPICAL", neg50.getFairnessCategory());

        // -25% -> score 50, BELOW_TYPICAL (boundary: variance < -25.0 is SIGNIFICANTLY_BELOW_TYPICAL)
        RentalListingDto neg25 = createListing("t-n25", "Indiranagar", 30000, 2, "APARTMENT", 1000, "tn25");
        engine.evaluateListing(neg25, widePool);
        assertEquals(-25.0, neg25.getVariancePercentage());
        assertEquals(50, neg25.getFairnessScore());
        assertEquals("BELOW_TYPICAL", neg25.getFairnessCategory());

        // -20% -> score 60, BELOW_TYPICAL
        RentalListingDto neg20 = createListing("t-n20", "Indiranagar", 32000, 2, "APARTMENT", 1000, "tn20");
        engine.evaluateListing(neg20, widePool);
        assertEquals(-20.0, neg20.getVariancePercentage());
        assertEquals(60, neg20.getFairnessScore());
        assertEquals("BELOW_TYPICAL", neg20.getFairnessCategory());

        // -10% -> score 80, FAIR (in-fence band: -15.0 <= variance <= +10.0)
        RentalListingDto neg10 = createListing("t-n10", "Indiranagar", 36000, 2, "APARTMENT", 1000, "tn10");
        engine.evaluateListing(neg10, widePool);
        assertEquals(-10.0, neg10.getVariancePercentage());
        assertEquals(80, neg10.getFairnessScore());
        assertEquals("FAIR", neg10.getFairnessCategory());

        // 0% -> score 100, FAIR
        RentalListingDto zeroVar = createListing("t-0", "Indiranagar", 40000, 2, "APARTMENT", 1000, "t0");
        engine.evaluateListing(zeroVar, widePool);
        assertEquals(0.0, zeroVar.getVariancePercentage());
        assertEquals(100, zeroVar.getFairnessScore());
        assertEquals("FAIR", zeroVar.getFairnessCategory());

        // +10% -> score 80, FAIR (upper inclusive boundary of FAIR)
        RentalListingDto pos10 = createListing("t-p10", "Indiranagar", 44000, 2, "APARTMENT", 1000, "tp10");
        engine.evaluateListing(pos10, widePool);
        assertEquals(10.0, pos10.getVariancePercentage());
        assertEquals(80, pos10.getFairnessScore());
        assertEquals("FAIR", pos10.getFairnessCategory());

        // +20% -> score 60, ABOVE_TYPICAL
        RentalListingDto pos20 = createListing("t-p20", "Indiranagar", 48000, 2, "APARTMENT", 1000, "tp20");
        engine.evaluateListing(pos20, widePool);
        assertEquals(20.0, pos20.getVariancePercentage());
        assertEquals(60, pos20.getFairnessScore());
        assertEquals("ABOVE_TYPICAL", pos20.getFairnessCategory());

        // +25% -> score 50, ABOVE_TYPICAL (upper inclusive boundary of ABOVE_TYPICAL)
        RentalListingDto pos25 = createListing("t-p25", "Indiranagar", 50000, 2, "APARTMENT", 1000, "tp25");
        engine.evaluateListing(pos25, widePool);
        assertEquals(25.0, pos25.getVariancePercentage());
        assertEquals(50, pos25.getFairnessScore());
        assertEquals("ABOVE_TYPICAL", pos25.getFairnessCategory());

        // +50% -> score 0, SIGNIFICANTLY_ABOVE_TYPICAL (NEVER ABOVE_TYPICAL, NEVER FAIR)
        RentalListingDto pos50 = createListing("t-p50", "Indiranagar", 60000, 2, "APARTMENT", 1000, "tp50");
        engine.evaluateListing(pos50, widePool);
        assertEquals(50.0, pos50.getVariancePercentage());
        assertEquals(0, pos50.getFairnessScore());
        assertEquals("SIGNIFICANTLY_ABOVE_TYPICAL", pos50.getFairnessCategory());
    }

    @Test
    void testDetermineCategoryExactBoundariesAndInvalidInputs() {
        FairnessEngineService.BaselineStats stats = new FairnessEngineService.BaselineStats(
                8, 40000, 40000, 28000, 52000, 24000, 0, 88000, 40.0, 1
        );

        // Exact threshold boundaries (in-fence)
        assertEquals("SIGNIFICANTLY_BELOW_TYPICAL", engine.determineCategory(29960, stats, -25.1, false));
        assertEquals("BELOW_TYPICAL", engine.determineCategory(30000, stats, -25.0, false));
        assertEquals("BELOW_TYPICAL", engine.determineCategory(33960, stats, -15.1, false));
        assertEquals("FAIR", engine.determineCategory(34000, stats, -15.0, false));
        assertEquals("FAIR", engine.determineCategory(40000, stats, 0.0, false));
        assertEquals("FAIR", engine.determineCategory(44000, stats, 10.0, false));
        assertEquals("ABOVE_TYPICAL", engine.determineCategory(44040, stats, 10.1, false));
        assertEquals("ABOVE_TYPICAL", engine.determineCategory(50000, stats, 25.0, false));
        assertEquals("SIGNIFICANTLY_ABOVE_TYPICAL", engine.determineCategory(50040, stats, 25.1, false));

        // Zero-score extreme signed variances
        assertEquals("SIGNIFICANTLY_BELOW_TYPICAL", engine.determineCategory(20000, stats, -50.0, false));
        assertEquals("SIGNIFICANTLY_ABOVE_TYPICAL", engine.determineCategory(60000, stats, 50.0, false));

        // NaN and Infinite variances must return null, never default to a category
        assertNull(engine.determineCategory(40000, stats, Double.NaN, false));
        assertNull(engine.determineCategory(40000, stats, Double.POSITIVE_INFINITY, false));
        assertNull(engine.determineCategory(40000, stats, Double.NEGATIVE_INFINITY, false));
    }

    @Test
    void testZeroIqrDoesNotFlagNearMedianListingAsOutlier() {
        // 3 identical comparables at 30,000 -> IQR = 0
        List<RentalListingDto> identicalPool = List.of(
                createListing("eq1", "Whitefield", 30000, 2, "APARTMENT", 1000, "eu1"),
                createListing("eq2", "Whitefield", 30000, 2, "APARTMENT", 1000, "eu2"),
                createListing("eq3", "Whitefield", 30000, 2, "APARTMENT", 1000, "eu3")
        );

        // +3.3% above median (31,000) must be FAIR, NOT a statistical outlier!
        RentalListingDto nearMedian = createListing("eq-t", "Whitefield", 31000, 2, "APARTMENT", 1000, "eut");
        engine.evaluateListing(nearMedian, identicalPool);

        assertFalse(nearMedian.getIsStatisticalOutlier(), "Zero IQR must not falsely trigger outlier fence for +3.3% variance");
        assertEquals("FAIR", nearMedian.getFairnessCategory());
        assertEquals(93, nearMedian.getFairnessScore());
    }

    @Test
    void testDeterministicConfidenceScore() {
        RentalListingDto target = createListing("t", "Whitefield", 30000, 2, "APARTMENT", 1000, "url");
        target.setFurnishing("SEMI_FURNISHED");
        target.setBathrooms(2);

        // High evidence: N >= 10 (0.50), Tier 1 (0.30), complete target (0.20) => 1.00
        assertEquals(1.00, engine.calculateConfidence(12, 1, target));

        // Moderate evidence: N = 6 (0.35), Tier 2 (0.20), complete target (0.20) => 0.75
        assertEquals(0.75, engine.calculateConfidence(6, 2, target));

        // Low evidence: N = 2 (0.10), Tier 3 (0.15), partial target (rent + area only: 0.14) => 0.39
        RentalListingDto partial = createListing("p", "Whitefield", 30000, 2, "APARTMENT", 1000, "url");
        partial.setFurnishing(null);
        partial.setBathrooms(null);
        assertEquals(0.39, engine.calculateConfidence(2, 3, partial));

        // Zero sample: 0 comparables => 0.00 + 0.10 + 0.20 = 0.30
        assertEquals(0.30, engine.calculateConfidence(0, 4, target));

        // Missing target rent => null
        RentalListingDto unpriced = new RentalListingDto();
        assertNull(engine.calculateConfidence(10, 1, unpriced));
    }

    @Test
    void testPricePerSqftRequiresBothValidRentAndArea() {
        RentalListingDto bothValid = createListing("1", "Whitefield", 35000, 2, "APARTMENT", 1000, "u1");
        engine.evaluateListing(bothValid, Collections.emptyList());
        assertEquals(35.0, bothValid.getPricePerSqft());

        RentalListingDto missingArea = createListing("2", "Whitefield", 35000, 2, "APARTMENT", null, "u2");
        engine.evaluateListing(missingArea, Collections.emptyList());
        assertNull(missingArea.getPricePerSqft(), "Missing area must result in null price per sqft");

        RentalListingDto zeroArea = createListing("3", "Whitefield", 35000, 2, "APARTMENT", 0, "u3");
        engine.evaluateListing(zeroArea, Collections.emptyList());
        assertNull(zeroArea.getPricePerSqft(), "Zero area must result in null price per sqft");
    }

    @Test
    void testComparableSelectionCascade() {
        RentalListingDto target = createListing("t", "Whitefield", 35000, 2, "APARTMENT", 1000, "ut");

        // Tier 1 matching candidates: exact BHK (2), compatible property type (APARTMENT), area within +-30% (700-1300)
        List<RentalListingDto> tier1Candidates = List.of(
                createListing("c1", "Whitefield", 32000, 2, "APARTMENT", 950, "u1"),
                createListing("c2", "Whitefield", 34000, 2, "BUILDER_FLOOR", 1050, "u2"),
                createListing("c3", "Whitefield", 36000, 2, "GATED_COMMUNITY", 1100, "u3")
        );

        List<RentalListingDto> selectedTier1 = engine.selectComparables(target, tier1Candidates);
        assertEquals(3, selectedTier1.size());

        // When tier 1 < 3, falls back to Tier 2 (area relaxed)
        List<RentalListingDto> tier2Candidates = List.of(
                createListing("c1", "Whitefield", 32000, 2, "APARTMENT", 1500, "u1"), // Area > 1300
                createListing("c2", "Whitefield", 34000, 2, "BUILDER_FLOOR", 1600, "u2"),
                createListing("c3", "Whitefield", 36000, 2, "GATED_COMMUNITY", 1700, "u3")
        );
        List<RentalListingDto> selectedTier2 = engine.selectComparables(target, tier2Candidates);
        assertEquals(3, selectedTier2.size(), "Should fall back to Tier 2 when area constraint has < 3 matches");

        // When property type differs (e.g. VILLA), falls back to Tier 3 (BHK match in locality)
        List<RentalListingDto> tier3Candidates = List.of(
                createListing("c1", "Whitefield", 45000, 2, "VILLA", 1800, "u1"),
                createListing("c2", "Whitefield", 48000, 2, "INDEPENDENT_HOUSE", 1900, "u2")
        );
        List<RentalListingDto> selectedTier3 = engine.selectComparables(target, tier3Candidates);
        assertEquals(2, selectedTier3.size(), "Should fall back to Tier 3 when compatible property type has < 3 matches");
    }

    @Test
    void testLowDataHandling() {
        RentalListingDto target = createListing("t", "Whitefield", 35000, 2, "APARTMENT", 1000, "ut");

        // 1. Zero comparables
        engine.evaluateListing(target, Collections.emptyList());
        assertEquals(0, target.getComparableCount());
        assertNull(target.getFairnessCategory());
        assertNull(target.getFairnessScore());
        assertNull(target.getVariancePercentage());
        assertTrue(target.getFairnessExplanation().contains("No comparable priced listings found"));

        // 2. Insufficient comparables (1-2 comparables)
        RentalListingDto comp1 = createListing("c1", "Whitefield", 32000, 2, "APARTMENT", 1000, "u1");
        RentalListingDto comp2 = createListing("c2", "Whitefield", 36000, 2, "APARTMENT", 1000, "u2");

        engine.evaluateListing(target, List.of(comp1, comp2));
        assertEquals(2, target.getComparableCount());
        assertNotNull(target.getFairnessCategory());
        assertNotNull(target.getFairnessScore());
        assertTrue(target.getConfidenceScore() <= 0.45, "Small sample of 2 must have low confidence <= 0.45");
        assertTrue(target.getFairnessExplanation().contains("Limited comparable sample: only 2"));

        // 3. Target has missing rent
        RentalListingDto unpricedTarget = createListing("t-no-rent", "Whitefield", 0, 2, "APARTMENT", 1000, "unpriced-url");
        unpricedTarget.setRentAmount(null);

        engine.evaluateListing(unpricedTarget, List.of(comp1, comp2));
        assertNull(unpricedTarget.getFairnessCategory());
        assertNull(unpricedTarget.getFairnessScore());
        assertNull(unpricedTarget.getVariancePercentage());
        assertNull(unpricedTarget.getPricePerSqft());
        assertNull(unpricedTarget.getComparableCount());
        assertNull(unpricedTarget.getConfidenceScore());
        assertTrue(unpricedTarget.getFairnessExplanation().contains("Pricing is unlisted or incomplete"));
    }

    @Test
    void testComparableMedianRentPopulationAndConsistency() {
        // Build comparable cluster with median = 13,500
        // e.g., 5 comparables: 11,000, 12,500, 13,500, 14,500, 16,000 -> median is 13,500
        List<RentalListingDto> comparables = List.of(
                createListing("c1", "Whitefield", 11000, 2, "APARTMENT", 1000, "u1"),
                createListing("c2", "Whitefield", 12500, 2, "APARTMENT", 1000, "u2"),
                createListing("c3", "Whitefield", 13500, 2, "APARTMENT", 1000, "u3"),
                createListing("c4", "Whitefield", 14500, 2, "APARTMENT", 1000, "u4"),
                createListing("c5", "Whitefield", 16000, 2, "APARTMENT", 1000, "u5")
        );

        // Case A: ₹7,000 vs ₹13,500 median
        // Variance: ((7000 - 13500) / 13500) * 100 = -48.148% -> -48.1%
        // Score: round(100 - |-48.1| * 2) = round(100 - 96.2) = 4
        // Category: SIGNIFICANTLY_BELOW_TYPICAL
        // Rupee Diff: 7000 - 13500 = -6500
        RentalListingDto targetA = createListing("target-A", "Whitefield", 7000, 2, "APARTMENT", 1000, "uA");
        engine.evaluateListing(targetA, comparables);

        assertNotNull(targetA.getComparableMedianRent(), "Comparable median rent must be populated");
        assertEquals(13500, targetA.getComparableMedianRent(), "Comparable median rent must equal 13,500");
        assertEquals(-48.1, targetA.getVariancePercentage(), 0.01, "Variance must be -48.1%");
        assertEquals(4, targetA.getFairnessScore(), "Fairness score must be 4");
        assertEquals("SIGNIFICANTLY_BELOW_TYPICAL", targetA.getFairnessCategory());
        assertFalse(targetA.getFairnessExplanation().contains("--"), "Explanation must not contain double negative symbols");
        assertFalse(targetA.getFairnessExplanation().contains("-48.1% below"), "Explanation must not say '-48.1% below'");
        assertTrue(targetA.getFairnessExplanation().contains("48.1% below the comparable median (₹13,500/mo)"),
                "Explanation must use positive magnitude with 'below the comparable median'");

        // Case B: ₹20,000 vs ₹13,500 median
        // Variance: ((20000 - 13500) / 13500) * 100 = +48.148% -> +48.1%
        // Score: round(100 - |48.1| * 2) = round(100 - 96.2) = 4
        // Category: SIGNIFICANTLY_ABOVE_TYPICAL
        // Rupee Diff: 20000 - 13500 = +6500
        RentalListingDto targetB = createListing("target-B", "Whitefield", 20000, 2, "APARTMENT", 1000, "uB");
        engine.evaluateListing(targetB, comparables);

        assertNotNull(targetB.getComparableMedianRent(), "Comparable median rent must be populated");
        assertEquals(13500, targetB.getComparableMedianRent(), "Comparable median rent must equal 13,500");
        assertEquals(48.1, targetB.getVariancePercentage(), 0.01, "Variance must be +48.1%");
        assertEquals(4, targetB.getFairnessScore(), "Fairness score must be 4");
        assertEquals("SIGNIFICANTLY_ABOVE_TYPICAL", targetB.getFairnessCategory());
        assertTrue(targetB.getFairnessExplanation().contains("48.1% above the comparable median (₹13,500/mo)"),
                "Explanation must use positive magnitude with 'above the comparable median'");

        // Case C: Null handling when comparables are empty or unpriced
        RentalListingDto emptyTarget = createListing("target-empty", "Whitefield", 15000, 2, "APARTMENT", 1000, "uE");
        engine.evaluateListing(emptyTarget, Collections.emptyList());
        assertNull(emptyTarget.getComparableMedianRent(), "Comparable median rent must be null when comparables are empty");
    }
}
