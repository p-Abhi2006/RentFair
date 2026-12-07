package com.rentfair.controller;

import com.rentfair.dto.MarketBaselineDto;
import com.rentfair.service.MarketBaselineService;
import com.rentfair.util.SearchInputValidator;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MarketBaselineController {

    private final MarketBaselineService baselineService;

    public MarketBaselineController(MarketBaselineService baselineService) {
        this.baselineService = baselineService;
    }

    @GetMapping({"/api/v1/market-baseline", "/api/market-baseline"})
    public ResponseEntity<MarketBaselineDto> getMarketBaseline(
            @RequestParam(required = false) String locality,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) Integer bhk
    ) {
        String rawLocality = (locality != null && !locality.trim().isEmpty())
                ? locality
                : ((location != null && !location.trim().isEmpty()) ? location : "Whitefield, Bangalore");
        String effectiveLocality = SearchInputValidator.validateLocation(rawLocality, "locality");
        SearchInputValidator.validateBhk(bhk);
        MarketBaselineDto baseline = baselineService.getBaseline(effectiveLocality, bhk);
        return ResponseEntity.ok(baseline);
    }
}
