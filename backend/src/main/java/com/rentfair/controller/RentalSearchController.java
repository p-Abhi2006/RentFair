package com.rentfair.controller;

import com.rentfair.dto.RentalListingDto;
import com.rentfair.dto.RentalSearchRequest;
import com.rentfair.exception.InvalidSearchParameterException;
import com.rentfair.service.RentalSearchService;
import com.rentfair.util.SearchInputValidator;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;

@RestController
public class RentalSearchController {

    private final RentalSearchService rentalSearchService;
    private final com.rentfair.repository.RentalListingRepository rentalListingRepository;

    public RentalSearchController(RentalSearchService rentalSearchService,
                                  com.rentfair.repository.RentalListingRepository rentalListingRepository) {
        this.rentalSearchService = rentalSearchService;
        this.rentalListingRepository = rentalListingRepository;
    }

    /**
     * Primary rental search endpoint matching both /api/rentals/search and /api/v1/rentals.
     * Dispatches query to SerpApi, parses organic results, and returns clean DTOs.
     */
    @GetMapping({"/api/rentals/search", "/api/v1/rentals"})
    public ResponseEntity<List<RentalListingDto>> searchRentals(
            @RequestParam(required = false) String location,
            @RequestParam(required = false) String locality,
            @RequestParam(required = false, defaultValue = "all") String bhk,
            @RequestParam(required = false, defaultValue = "all") String propertyType,
            @RequestParam(required = false) Integer minRent,
            @RequestParam(required = false) Integer maxRent,
            @RequestParam(required = false) Integer minArea,
            @RequestParam(required = false) Integer maxArea,
            @RequestParam(required = false, defaultValue = "all") String furnishing,
            @RequestParam(required = false, defaultValue = "fairness") String sortBy
    ) {
        String rawEffectiveLocation = (location != null && !location.trim().isEmpty())
                ? location
                : ((locality != null && !locality.trim().isEmpty()) ? locality : "Whitefield, Bangalore");

        String effectiveLocation = SearchInputValidator.validateLocation(rawEffectiveLocation, "location");
        String validatedBhk = SearchInputValidator.validateMaxLength(bhk, SearchInputValidator.MAX_BHK_LENGTH, "bhk");
        String validatedPropertyType = SearchInputValidator.validateMaxLength(
                propertyType, SearchInputValidator.MAX_PROPERTY_TYPE_LENGTH, "propertyType");
        String validatedFurnishing = SearchInputValidator.validateMaxLength(
                furnishing, SearchInputValidator.MAX_FURNISHING_LENGTH, "furnishing");
        String validatedSortBy = SearchInputValidator.validateMaxLength(
                sortBy, SearchInputValidator.MAX_SORT_BY_LENGTH, "sortBy");

        SearchInputValidator.validateNumericBounds(
                minRent, maxRent, SearchInputValidator.MAX_RENT, "minRent", "maxRent");
        SearchInputValidator.validateNumericBounds(
                minArea, maxArea, SearchInputValidator.MAX_AREA_SQFT, "minArea", "maxArea");

        RentalSearchRequest request = new RentalSearchRequest(
                effectiveLocation,
                validatedBhk,
                validatedPropertyType,
                minRent,
                maxRent,
                minArea,
                maxArea,
                validatedFurnishing,
                validatedSortBy
        );

        List<RentalListingDto> results = rentalSearchService.search(request);
        return ResponseEntity.ok(results);
    }

    /**
     * Comparison lookup endpoint for multiple listing IDs
     */
    @GetMapping("/api/v1/rentals/compare")
    public ResponseEntity<List<RentalListingDto>> compareRentals(
            @RequestParam(required = false, defaultValue = "") String ids
    ) {
        if (ids == null || ids.trim().isEmpty()) {
            return ResponseEntity.ok(List.of());
        }

        if (ids.length() > SearchInputValidator.MAX_COMPARE_IDS * (SearchInputValidator.MAX_LISTING_ID_LENGTH + 2)) {
            throw new InvalidSearchParameterException("ids parameter exceeds maximum allowed length.");
        }

        List<String> rawIds = Arrays.stream(ids.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        List<String> idList = SearchInputValidator.validateListingIdList(rawIds);

        List<RentalListingDto> matched = rentalListingRepository.findAllById(idList).stream()
                .map(this::mapEntityToDto)
                .toList();

        return ResponseEntity.ok(matched);
    }

    /**
     * Single listing detail lookup
     */
    @GetMapping("/api/v1/rentals/{id}")
    public ResponseEntity<RentalListingDto> getListingById(@PathVariable String id) {
        String validatedId = SearchInputValidator.validateListingId(id);
        return rentalListingRepository.findById(validatedId)
                .map(this::mapEntityToDto)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    private RentalListingDto mapEntityToDto(com.rentfair.model.RentalListingEntity entity) {
        RentalListingDto dto = new RentalListingDto();
        dto.setId(entity.getId());
        dto.setTitle(entity.getTitle());
        dto.setSourcePlatform(entity.getSourcePlatform());
        dto.setSourceUrl(entity.getSourceUrl());
        dto.setSnippet(entity.getSnippet());
        dto.setLocality(entity.getLocality());
        dto.setSubLocality(entity.getSubLocality());
        dto.setCity(entity.getCity());
        dto.setRentAmount(entity.getRentAmount());
        dto.setDepositAmount(entity.getDepositAmount());
        dto.setBhk(entity.getBhk());
        dto.setPropertyType(entity.getPropertyType());
        dto.setCarpetAreaSqft(entity.getCarpetAreaSqft());
        dto.setFurnishing(entity.getFurnishing());
        dto.setBathrooms(entity.getBathrooms());
        dto.setPricePerSqft(entity.getPricePerSqft());
        dto.setFairnessScore(entity.getFairnessScore());
        dto.setFairnessCategory(entity.getFairnessCategory());
        dto.setVariancePercentage(entity.getVariancePercentage());
        dto.setConfidenceScore(entity.getConfidenceScore());
        dto.setComparableCount(entity.getComparableCount());
        dto.setFairnessExplanation(entity.getFairnessExplanation());
        dto.setIsStatisticalOutlier(entity.getIsStatisticalOutlier());
        dto.setImageUrl(entity.getImageUrl());
        dto.setIsPlaceholder(false);
        if (entity.getCreatedAt() != null) {
            dto.setScrapedAt(entity.getCreatedAt().toString());
        }
        dto.setRetrievalTimestamp(entity.getRetrievalTimestamp());
        dto.setExtractionStatus(entity.getExtractionStatus());
        dto.setPriceExplicitlyExtracted(entity.getPriceExplicitlyExtracted());
        dto.setAreaExplicitlyExtracted(entity.getAreaExplicitlyExtracted());
        dto.setFairnessAnalysisPerformed(entity.getFairnessAnalysisPerformed());
        return dto;
    }
}
