package com.rentfair.controller;

import com.rentfair.dto.finance.MultiPropertyComparisonRequestDto;
import com.rentfair.dto.finance.MultiPropertyComparisonResponseDto;
import com.rentfair.dto.finance.SingleAffordabilityRequestDto;
import com.rentfair.dto.finance.SingleAffordabilityResponseDto;
import com.rentfair.service.AffordabilityCalculationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping({"/api/v1/finance/affordability", "/api/v2/finance/affordability"})
public class AffordabilityController {

    private final AffordabilityCalculationService affordabilityCalculationService;

    public AffordabilityController(AffordabilityCalculationService affordabilityCalculationService) {
        this.affordabilityCalculationService = affordabilityCalculationService;
    }

    /**
     * Evaluates a single rental property against the user's financial profile,
     * calculating monthly cash-flow burden and upfront move-in capital drain.
     */
    @PostMapping({"/evaluate", ""})
    public ResponseEntity<SingleAffordabilityResponseDto> evaluateProperty(
            @Valid @RequestBody SingleAffordabilityRequestDto request
    ) {
        SingleAffordabilityResponseDto response = affordabilityCalculationService.evaluateProperty(request);
        return ResponseEntity.ok(response);
    }

    /**
     * Compares up to 4 rental properties against a single user financial profile,
     * generating rankings and comparative savings insights.
     */
    @PostMapping("/compare")
    public ResponseEntity<MultiPropertyComparisonResponseDto> compareProperties(
            @Valid @RequestBody MultiPropertyComparisonRequestDto request
    ) {
        MultiPropertyComparisonResponseDto response = affordabilityCalculationService.compareProperties(request);
        return ResponseEntity.ok(response);
    }
}
