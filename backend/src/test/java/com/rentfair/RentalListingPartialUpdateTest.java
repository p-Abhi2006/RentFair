package com.rentfair;

import com.rentfair.dto.RentalListingDto;
import com.rentfair.model.RentalListingEntity;
import com.rentfair.repository.RentalListingRepository;
import com.rentfair.service.FairnessEngineService;
import com.rentfair.service.RentalListingPersistenceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class RentalListingPartialUpdateTest {

    @Autowired
    private RentalListingPersistenceService persistenceService;

    @Autowired
    private RentalListingRepository rentalListingRepository;

    @Autowired
    private FairnessEngineService fairnessEngineService;

    private RentalListingDto buildFullListing(String id) {
        RentalListingDto dto = new RentalListingDto();
        dto.setId(id);
        dto.setTitle("2 BHK Apartment in Indiranagar");
        dto.setSourcePlatform("NoBroker");
        dto.setSourceUrl("https://www.nobroker.in/property/" + id);
        dto.setSnippet("Rent ₹40,000 per month, deposit ₹2,00,000, 1000 sq ft, 2 bathrooms, semi furnished.");
        dto.setLocality("Indiranagar");
        dto.setSubLocality("Stage 2");
        dto.setCity("Bengaluru");
        dto.setRentAmount(40000);
        dto.setDepositAmount(200000);
        dto.setBhk(2);
        dto.setPropertyType("APARTMENT");
        dto.setCarpetAreaSqft(1000);
        dto.setFurnishing("SEMI_FURNISHED");
        dto.setBathrooms(2);
        dto.setPricePerSqft(40.0);
        dto.setImageUrl("https://cdn.nobroker.in/images/" + id + ".jpg");
        dto.setRetrievalTimestamp("2026-12-07T08:00:00Z");
        dto.setExtractionStatus("COMPLETE");
        dto.setPriceExplicitlyExtracted(true);
        dto.setAreaExplicitlyExtracted(true);
        dto.setFairnessScore(84);
        dto.setFairnessCategory("FAIR");
        dto.setVariancePercentage(-4.5);
        dto.setConfidenceScore(0.85);
        dto.setComparableCount(6);
        dto.setFairnessExplanation("Within typical market band.");
        dto.setIsStatisticalOutlier(false);
        dto.setFairnessAnalysisPerformed(true);
        return dto;
    }

    @Test
    void testNullOptionalFieldsPreserveExistingValues() {
        String id = "rf-partial-null-preserve-1";
        persistenceService.upsertListings(List.of(buildFullListing(id)));
        Instant createdAt = rentalListingRepository.findById(id).orElseThrow().getCreatedAt();

        RentalListingDto partial = new RentalListingDto();
        partial.setId(id);
        partial.setTitle("2 BHK Apartment in Indiranagar Updated");
        partial.setExtractionStatus("MINIMAL");
        partial.setPriceExplicitlyExtracted(false);
        partial.setAreaExplicitlyExtracted(false);

        persistenceService.upsertListings(List.of(partial));

        RentalListingEntity updated = rentalListingRepository.findById(id).orElseThrow();
        assertEquals(createdAt, updated.getCreatedAt());
        assertEquals("2 BHK Apartment in Indiranagar Updated", updated.getTitle());
        assertEquals("NoBroker", updated.getSourcePlatform());
        assertEquals("https://www.nobroker.in/property/" + id, updated.getSourceUrl());
        assertEquals("Indiranagar", updated.getLocality());
        assertEquals("Stage 2", updated.getSubLocality());
        assertEquals("Bengaluru", updated.getCity());
        assertEquals(40000, updated.getRentAmount());
        assertEquals(200000, updated.getDepositAmount());
        assertEquals(2, updated.getBhk());
        assertEquals("APARTMENT", updated.getPropertyType());
        assertEquals(1000, updated.getCarpetAreaSqft());
        assertEquals("SEMI_FURNISHED", updated.getFurnishing());
        assertEquals(2, updated.getBathrooms());
        assertEquals(40.0, updated.getPricePerSqft());
        assertEquals("https://cdn.nobroker.in/images/" + id + ".jpg", updated.getImageUrl());
        assertEquals("COMPLETE", updated.getExtractionStatus());
        assertTrue(updated.getPriceExplicitlyExtracted());
        assertTrue(updated.getAreaExplicitlyExtracted());
    }

    @Test
    void testBlankSnippetAndSourceUrlPreserveExistingValues() {
        String id = "rf-partial-blank-text-1";
        persistenceService.upsertListings(List.of(buildFullListing(id)));

        RentalListingDto blankUpdate = new RentalListingDto();
        blankUpdate.setId(id);
        blankUpdate.setTitle("2 BHK Apartment in Indiranagar");
        blankUpdate.setSnippet("   ");
        blankUpdate.setSourceUrl("");

        persistenceService.upsertListings(List.of(blankUpdate));

        RentalListingEntity afterBlank = rentalListingRepository.findById(id).orElseThrow();
        assertEquals("Rent ₹40,000 per month, deposit ₹2,00,000, 1000 sq ft, 2 bathrooms, semi furnished.", afterBlank.getSnippet());
        assertEquals("https://www.nobroker.in/property/" + id, afterBlank.getSourceUrl());

        RentalListingDto explicitTextUpdate = new RentalListingDto();
        explicitTextUpdate.setId(id);
        explicitTextUpdate.setTitle("2 BHK Apartment in Indiranagar");
        explicitTextUpdate.setSnippet("Updated rent ₹42,000 per month with covered parking.");
        explicitTextUpdate.setSourceUrl("https://www.nobroker.in/property/" + id + "-v2");

        persistenceService.upsertListings(List.of(explicitTextUpdate));

        RentalListingEntity afterExplicit = rentalListingRepository.findById(id).orElseThrow();
        assertEquals("Updated rent ₹42,000 per month with covered parking.", afterExplicit.getSnippet());
        assertEquals("https://www.nobroker.in/property/" + id + "-v2", afterExplicit.getSourceUrl());
    }

    @Test
    void testNullTitleStillTriggersConstraintViolationAndPreservesOriginalRow() {
        String id = "rf-partial-null-title-1";
        persistenceService.upsertListings(List.of(buildFullListing(id)));

        RentalListingDto invalid = new RentalListingDto();
        invalid.setId(id);
        invalid.setTitle(null);
        invalid.setRentAmount(99000);
        invalid.setCity("Mumbai");

        assertThrows(DataIntegrityViolationException.class,
                () -> persistenceService.upsertListings(List.of(invalid)),
                "Null title on update must violate NOT NULL and propagate");

        RentalListingEntity preserved = rentalListingRepository.findById(id).orElseThrow();
        assertEquals("2 BHK Apartment in Indiranagar", preserved.getTitle());
        assertEquals(40000, preserved.getRentAmount());
        assertEquals("Bengaluru", preserved.getCity());
    }

    @Test
    void testUpdatingRentWhileRetainingAreaRecomputesPricePerSqft() {
        String id = "rf-partial-recompute-rent-1";
        persistenceService.upsertListings(List.of(buildFullListing(id)));

        RentalListingDto rentUpdate = new RentalListingDto();
        rentUpdate.setId(id);
        rentUpdate.setTitle("2 BHK Apartment in Indiranagar");
        rentUpdate.setRentAmount(46000);
        rentUpdate.setPriceExplicitlyExtracted(true);
        rentUpdate.setCarpetAreaSqft(null);
        rentUpdate.setAreaExplicitlyExtracted(false);
        rentUpdate.setPricePerSqft(null);
        rentUpdate.setExtractionStatus("PARTIAL");

        persistenceService.upsertListings(List.of(rentUpdate));

        RentalListingEntity updated = rentalListingRepository.findById(id).orElseThrow();
        assertEquals(46000, updated.getRentAmount());
        assertEquals(1000, updated.getCarpetAreaSqft());
        assertEquals(46.0, updated.getPricePerSqft());
        assertEquals("COMPLETE", updated.getExtractionStatus());
    }

    @Test
    void testUpdatingAreaWhileRetainingRentRecomputesPricePerSqft() {
        String id = "rf-partial-recompute-area-1";
        RentalListingDto initial = buildFullListing(id);
        initial.setRentAmount(45000);
        initial.setCarpetAreaSqft(1000);
        initial.setPricePerSqft(45.0);
        persistenceService.upsertListings(List.of(initial));

        RentalListingDto areaUpdate = new RentalListingDto();
        areaUpdate.setId(id);
        areaUpdate.setTitle("2 BHK Apartment in Indiranagar");
        areaUpdate.setRentAmount(null);
        areaUpdate.setPriceExplicitlyExtracted(false);
        areaUpdate.setCarpetAreaSqft(900);
        areaUpdate.setAreaExplicitlyExtracted(true);
        areaUpdate.setPricePerSqft(null);
        areaUpdate.setExtractionStatus("MINIMAL");

        persistenceService.upsertListings(List.of(areaUpdate));

        RentalListingEntity updated = rentalListingRepository.findById(id).orElseThrow();
        assertEquals(45000, updated.getRentAmount());
        assertEquals(900, updated.getCarpetAreaSqft());
        assertEquals(50.0, updated.getPricePerSqft());
        assertEquals("COMPLETE", updated.getExtractionStatus());
        assertTrue(updated.getPriceExplicitlyExtracted());
        assertTrue(updated.getAreaExplicitlyExtracted());
    }

    @Test
    void testExtractionProvenanceDoesNotFabricateExplicitFlagsForNonExplicitRetainedValues() {
        String id = "rf-partial-non-explicit-1";
        RentalListingDto nonExplicitInitial = new RentalListingDto();
        nonExplicitInitial.setId(id);
        nonExplicitInitial.setTitle("2 BHK Flat in HSR Layout");
        nonExplicitInitial.setLocality("HSR Layout");
        nonExplicitInitial.setRentAmount(30000);
        nonExplicitInitial.setCarpetAreaSqft(1000);
        nonExplicitInitial.setPricePerSqft(30.0);
        nonExplicitInitial.setPriceExplicitlyExtracted(false);
        nonExplicitInitial.setAreaExplicitlyExtracted(false);
        nonExplicitInitial.setExtractionStatus("MINIMAL");
        persistenceService.upsertListings(List.of(nonExplicitInitial));

        RentalListingDto subsequentPartial = new RentalListingDto();
        subsequentPartial.setId(id);
        subsequentPartial.setTitle("2 BHK Flat in HSR Layout");
        subsequentPartial.setRentAmount(null);
        subsequentPartial.setCarpetAreaSqft(null);
        subsequentPartial.setPriceExplicitlyExtracted(false);
        subsequentPartial.setAreaExplicitlyExtracted(false);
        subsequentPartial.setExtractionStatus("MINIMAL");
        persistenceService.upsertListings(List.of(subsequentPartial));

        RentalListingEntity after = rentalListingRepository.findById(id).orElseThrow();
        assertEquals(30000, after.getRentAmount());
        assertEquals(1000, after.getCarpetAreaSqft());
        assertFalse(after.getPriceExplicitlyExtracted(), "Retained value must not be marked explicitly extracted when it was false");
        assertFalse(after.getAreaExplicitlyExtracted(), "Retained area must not be marked explicitly extracted when it was false");
        assertEquals("MINIMAL", after.getExtractionStatus());
    }

    @Test
    void testRawSerpUpdatePreservesFairnessFlagsWhileExplicitFairnessUpdateApplies() {
        String id = "rf-partial-fairness-flags-1";
        RentalListingDto outlierAnalyzed = buildFullListing(id);
        outlierAnalyzed.setFairnessScore(32);
        outlierAnalyzed.setFairnessCategory("SIGNIFICANTLY_ABOVE_TYPICAL");
        outlierAnalyzed.setVariancePercentage(48.0);
        outlierAnalyzed.setIsStatisticalOutlier(true);
        outlierAnalyzed.setFairnessAnalysisPerformed(true);
        outlierAnalyzed.setComparableCount(5);
        outlierAnalyzed.setConfidenceScore(0.82);
        outlierAnalyzed.setFairnessExplanation("Exceeds upper IQR fence.");
        persistenceService.upsertListings(List.of(outlierAnalyzed));

        // 1. Raw SERP pass (MultiLocalitySearchService pattern: fairnessAnalysisPerformed=false, isStatisticalOutlier=false, all other fairness fields null)
        RentalListingDto rawSerpRefresh = new RentalListingDto();
        rawSerpRefresh.setId(id);
        rawSerpRefresh.setTitle("2 BHK Apartment in Indiranagar");
        rawSerpRefresh.setLocality("Indiranagar");
        rawSerpRefresh.setIsStatisticalOutlier(false);
        rawSerpRefresh.setFairnessAnalysisPerformed(false);
        persistenceService.upsertListings(List.of(rawSerpRefresh));

        RentalListingEntity afterRaw = rentalListingRepository.findById(id).orElseThrow();
        assertTrue(afterRaw.getFairnessAnalysisPerformed(), "Raw SERP pass must not reset fairnessAnalysisPerformed=true to false");
        assertTrue(afterRaw.getIsStatisticalOutlier(), "Raw SERP pass must not reset isStatisticalOutlier=true to false");
        assertEquals(32, afterRaw.getFairnessScore());
        assertEquals("SIGNIFICANTLY_ABOVE_TYPICAL", afterRaw.getFairnessCategory());
        assertEquals(48.0, afterRaw.getVariancePercentage());
        assertEquals(5, afterRaw.getComparableCount());

        // 2. Explicit FairnessEngineService update clearing outlier status when new market comps normalize it
        RentalListingDto explicitReeval = new RentalListingDto();
        explicitReeval.setId(id);
        explicitReeval.setTitle("2 BHK Apartment in Indiranagar");
        explicitReeval.setFairnessScore(86);
        explicitReeval.setFairnessCategory("FAIR");
        explicitReeval.setVariancePercentage(7.0);
        explicitReeval.setConfidenceScore(0.90);
        explicitReeval.setComparableCount(8);
        explicitReeval.setFairnessExplanation("Within typical market range across 8 comparables.");
        explicitReeval.setIsStatisticalOutlier(false);
        explicitReeval.setFairnessAnalysisPerformed(true);
        persistenceService.upsertListings(List.of(explicitReeval));

        RentalListingEntity afterExplicit = rentalListingRepository.findById(id).orElseThrow();
        assertTrue(afterExplicit.getFairnessAnalysisPerformed());
        assertFalse(afterExplicit.getIsStatisticalOutlier(), "Explicit fairness update must be able to clear outlier flag");
        assertEquals(86, afterExplicit.getFairnessScore());
        assertEquals("FAIR", afterExplicit.getFairnessCategory());
        assertEquals(8, afterExplicit.getComparableCount());
    }

    @Test
    void testZeroComparableReevaluationClearsStaleScoresWhilePreservingExplanation() {
        String id = "rf-partial-zero-comp-1";
        RentalListingDto scoredOutlier = buildFullListing(id);
        scoredOutlier.setFairnessScore(34);
        scoredOutlier.setFairnessCategory("SIGNIFICANTLY_ABOVE_TYPICAL");
        scoredOutlier.setVariancePercentage(42.5);
        scoredOutlier.setIsStatisticalOutlier(true);
        scoredOutlier.setFairnessAnalysisPerformed(true);
        scoredOutlier.setComparableCount(6);
        scoredOutlier.setConfidenceScore(0.85);
        scoredOutlier.setFairnessExplanation("Exceeds upper IQR fence.");
        persistenceService.upsertListings(List.of(scoredOutlier));

        // Explicit FairnessEngineService evaluation with 0 comparables
        RentalListingDto zeroCompInput = new RentalListingDto();
        zeroCompInput.setId(id);
        zeroCompInput.setTitle("2 BHK Apartment in Indiranagar");
        zeroCompInput.setLocality("Indiranagar");
        zeroCompInput.setRentAmount(40000);
        zeroCompInput.setCarpetAreaSqft(1000);
        fairnessEngineService.evaluateListing(zeroCompInput, List.of(zeroCompInput));

        persistenceService.upsertListings(List.of(zeroCompInput));

        RentalListingEntity updated = rentalListingRepository.findById(id).orElseThrow();
        assertNull(updated.getFairnessScore(), "Zero-comparable re-evaluation must clear stale fairnessScore");
        assertNull(updated.getFairnessCategory(), "Zero-comparable re-evaluation must clear stale fairnessCategory");
        assertNull(updated.getVariancePercentage(), "Zero-comparable re-evaluation must clear stale variancePercentage");
        assertEquals(0, updated.getComparableCount());
        assertEquals(zeroCompInput.getFairnessExplanation(), updated.getFairnessExplanation());
        assertFalse(updated.getFairnessAnalysisPerformed());
        assertFalse(updated.getIsStatisticalOutlier());
        assertEquals("Bengaluru", updated.getCity(), "Unrelated optional attributes stay preserved");
    }

    @Test
    void testPartialFairnessDtoCannotResetCompletedFairnessFlags() {
        String id = "rf-partial-fairness-guard-1";
        RentalListingDto analyzedOutlier = buildFullListing(id);
        analyzedOutlier.setFairnessScore(29);
        analyzedOutlier.setFairnessCategory("SIGNIFICANTLY_ABOVE_TYPICAL");
        analyzedOutlier.setVariancePercentage(52.0);
        analyzedOutlier.setIsStatisticalOutlier(true);
        analyzedOutlier.setFairnessAnalysisPerformed(true);
        analyzedOutlier.setComparableCount(7);
        analyzedOutlier.setConfidenceScore(0.88);
        analyzedOutlier.setFairnessExplanation("Substantially above IQR upper fence.");
        persistenceService.upsertListings(List.of(analyzedOutlier));

        // Partial DTO with confidenceScore + comparableCount=0 (no explanation), and default false flags
        RentalListingDto partialWithConfidenceOnly = new RentalListingDto();
        partialWithConfidenceOnly.setId(id);
        partialWithConfidenceOnly.setTitle("2 BHK Apartment in Indiranagar");
        partialWithConfidenceOnly.setConfidenceScore(0.65);
        partialWithConfidenceOnly.setComparableCount(0);
        partialWithConfidenceOnly.setIsStatisticalOutlier(false);
        partialWithConfidenceOnly.setFairnessAnalysisPerformed(false);
        persistenceService.upsertListings(List.of(partialWithConfidenceOnly));

        RentalListingEntity after = rentalListingRepository.findById(id).orElseThrow();
        assertTrue(after.getFairnessAnalysisPerformed(), "Partial fairness DTO must not reset fairnessAnalysisPerformed");
        assertTrue(after.getIsStatisticalOutlier(), "Partial fairness DTO must not reset isStatisticalOutlier");
        assertEquals(29, after.getFairnessScore(), "Partial fairness DTO must not clear fairnessScore");
        assertEquals("SIGNIFICANTLY_ABOVE_TYPICAL", after.getFairnessCategory());
        assertEquals(52.0, after.getVariancePercentage());
    }
}
