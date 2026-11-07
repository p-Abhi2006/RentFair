package com.rentfair.controller;

import com.rentfair.dto.LocationComparisonRequest;
import com.rentfair.dto.LocationComparisonResponse;
import com.rentfair.exception.InvalidSearchParameterException;
import com.rentfair.ratelimit.ClientIpResolver;
import com.rentfair.ratelimit.RateLimitService;
import com.rentfair.service.MultiLocalitySearchService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;

@RestController
public class MarketComparisonController {

    private final MultiLocalitySearchService multiLocalitySearchService;
    private final RateLimitService rateLimitService;
    private final ClientIpResolver clientIpResolver;

    public MarketComparisonController(MultiLocalitySearchService multiLocalitySearchService) {
        this(multiLocalitySearchService, null, null);
    }

    @Autowired
    public MarketComparisonController(MultiLocalitySearchService multiLocalitySearchService,
                                    RateLimitService rateLimitService,
                                    ClientIpResolver clientIpResolver) {
        this.multiLocalitySearchService = multiLocalitySearchService;
        this.rateLimitService = rateLimitService;
        this.clientIpResolver = clientIpResolver;
    }

    /**
     * Overload for direct programmatic / test invocations without HttpServletRequest.
     */
    public ResponseEntity<LocationComparisonResponse> compareMarketsPost(LocationComparisonRequest request) {
        return compareMarketsPost(request, null);
    }

    /**
     * Cross-locality market comparison via POST with JSON body.
     * Enforces strict validation prior to consuming weighted rate-limit tokens.
     */
    @PostMapping({"/api/v1/market-comparison", "/api/market-comparison"})
    public ResponseEntity<LocationComparisonResponse> compareMarketsPost(
            @RequestBody LocationComparisonRequest request,
            HttpServletRequest httpRequest
    ) {
        if (request == null) {
            throw new InvalidSearchParameterException("Request body must not be null.");
        }

        if (request.getLocations() == null) {
            throw new InvalidSearchParameterException("Locations list must be provided.");
        }

        List<String> validLocations = request.getLocations().stream()
                .filter(s -> s != null && !s.trim().isEmpty())
                .map(String::trim)
                .distinct()
                .toList();

        if (validLocations.size() < 2 || validLocations.size() > 5) {
            throw new InvalidSearchParameterException(
                    "Cross-locality comparison requires between 2 and 5 distinct locations. Provided: " + validLocations.size()
            );
        }

        // Validate optional filter parameters
        if (request.getBhk() != null && request.getBhk() < 0) {
            throw new InvalidSearchParameterException("BHK must be non-negative.");
        }
        if (request.getMinArea() != null && request.getMinArea() < 0) {
            throw new InvalidSearchParameterException("minArea must be a positive number.");
        }
        if (request.getMaxArea() != null && request.getMaxArea() < 0) {
            throw new InvalidSearchParameterException("maxArea must be a positive number.");
        }
        if (request.getMinArea() != null && request.getMaxArea() != null && request.getMinArea() > request.getMaxArea()) {
            throw new InvalidSearchParameterException("minArea cannot be greater than maxArea.");
        }

        // Consume weighted rate-limit tokens ONLY after all validations pass
        if (rateLimitService != null && clientIpResolver != null) {
            String clientIp = httpRequest != null ? clientIpResolver.resolveClientIp(httpRequest) : "127.0.0.1";
            rateLimitService.consumeComparisonTokens(clientIp, validLocations.size());
        }

        LocationComparisonResponse response = multiLocalitySearchService.compareLocations(request);
        return ResponseEntity.ok(response);
    }

    /**
     * Overload for direct programmatic / test invocations without HttpServletRequest.
     */
    public ResponseEntity<LocationComparisonResponse> compareMarketsGet(
            String locations,
            List<String> locationList,
            String bhk,
            String propertyType,
            String furnishing,
            Integer minArea,
            Integer maxArea
    ) {
        return compareMarketsGet(locations, locationList, bhk, propertyType, furnishing, minArea, maxArea, null);
    }

    /**
     * Cross-locality market comparison via GET with query parameters.
     * Enforces strict validation prior to consuming weighted rate-limit tokens.
     */
    @GetMapping({"/api/v1/market-comparison", "/api/market-comparison"})
    public ResponseEntity<LocationComparisonResponse> compareMarketsGet(
            @RequestParam(required = false) String locations,
            @RequestParam(required = false, name = "location") List<String> locationList,
            @RequestParam(required = false, defaultValue = "2") String bhk,
            @RequestParam(required = false, defaultValue = "all") String propertyType,
            @RequestParam(required = false, defaultValue = "all") String furnishing,
            @RequestParam(required = false) Integer minArea,
            @RequestParam(required = false) Integer maxArea,
            HttpServletRequest httpRequest
    ) {
        // 1. Extract and validate locations
        List<String> locs;
        if (locations != null && !locations.trim().isEmpty()) {
            locs = Arrays.stream(locations.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .distinct()
                    .toList();
        } else if (locationList != null && !locationList.isEmpty()) {
            locs = locationList.stream()
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .distinct()
                    .toList();
        } else {
            throw new InvalidSearchParameterException("Locations parameter must be provided.");
        }

        if (locs.size() < 2 || locs.size() > 5) {
            throw new InvalidSearchParameterException(
                    "Cross-locality comparison requires between 2 and 5 distinct locations. Provided: " + locs.size()
            );
        }

        // 2. Parse and validate BHK before token consumption
        Integer parsedBhk = null;
        if (bhk != null && !bhk.trim().isEmpty() && !bhk.trim().equalsIgnoreCase("all")) {
            try {
                parsedBhk = Integer.parseInt(bhk.trim());
                if (parsedBhk < 0) {
                    throw new InvalidSearchParameterException("Invalid BHK parameter: " + bhk);
                }
            } catch (NumberFormatException e) {
                throw new InvalidSearchParameterException("Invalid BHK parameter: " + bhk);
            }
        }

        // 3. Validate Area filters before token consumption
        if (minArea != null && minArea < 0) {
            throw new InvalidSearchParameterException("minArea must be a positive number.");
        }
        if (maxArea != null && maxArea < 0) {
            throw new InvalidSearchParameterException("maxArea must be a positive number.");
        }
        if (minArea != null && maxArea != null && minArea > maxArea) {
            throw new InvalidSearchParameterException("minArea cannot be greater than maxArea.");
        }

        // 4. Consume weighted rate-limit tokens ONLY after all validations pass
        if (rateLimitService != null && clientIpResolver != null) {
            String clientIp = httpRequest != null ? clientIpResolver.resolveClientIp(httpRequest) : "127.0.0.1";
            rateLimitService.consumeComparisonTokens(clientIp, locs.size());
        }

        LocationComparisonRequest request = new LocationComparisonRequest(
                locs,
                parsedBhk,
                propertyType,
                furnishing,
                minArea,
                maxArea
        );

        LocationComparisonResponse response = multiLocalitySearchService.compareLocations(request);
        return ResponseEntity.ok(response);
    }
}
