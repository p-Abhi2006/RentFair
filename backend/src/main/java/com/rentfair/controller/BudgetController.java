package com.rentfair.controller;

import com.rentfair.dto.finance.HousingBudgetRequestDto;
import com.rentfair.dto.finance.HousingBudgetResponseDto;
import com.rentfair.service.BudgetCalculationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping({"/api/v1/finance/budget", "/api/v2/finance/budget"})
public class BudgetController {

    private final BudgetCalculationService budgetCalculationService;

    public BudgetController(BudgetCalculationService budgetCalculationService) {
        this.budgetCalculationService = budgetCalculationService;
    }

    /**
     * Calculates the smart housing budget, affordability ceilings, multi-tier allocations,
     * and living expense ratios based on user financial commitments.
     */
    @PostMapping({"", "/calculate"})
    public ResponseEntity<HousingBudgetResponseDto> calculateBudget(
            @Valid @RequestBody HousingBudgetRequestDto request
    ) {
        HousingBudgetResponseDto result = budgetCalculationService.calculateBudget(request);
        return ResponseEntity.ok(result);
    }
}

