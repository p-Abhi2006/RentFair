package com.rentfair.controller;

import com.rentfair.dto.finance.*;
import com.rentfair.service.AiFinancialAdvisorService;
import com.rentfair.service.HousingStressTestService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST Controller exposing AI Financial Advisory and Housing Stress Testing capabilities.
 * All responses are strictly grounded in verified deterministic calculations
 * with clear provenance metadata (GEMINI_AI or RULE_BASED_FALLBACK).
 */
@RestController
@RequestMapping
public class AiFinancialAdvisorController {

    private static final Logger log = LoggerFactory.getLogger(AiFinancialAdvisorController.class);

    private final AiFinancialAdvisorService advisorService;
    private final HousingStressTestService stressTestService;

    public AiFinancialAdvisorController(
            AiFinancialAdvisorService advisorService,
            HousingStressTestService stressTestService
    ) {
        this.advisorService = advisorService;
        this.stressTestService = stressTestService;
    }

    /**
     * Generates a grounded financial diagnosis and strategic lease evaluation.
     */
    @PostMapping({"/api/v1/finance/advisor/diagnose", "/api/v2/finance/advisor/diagnose"})
    public ResponseEntity<AiDiagnosisResponseDto> generateDiagnosis(
            @Valid @RequestBody AiDiagnosisRequestDto request
    ) {
        log.info("Received AI financial diagnosis request for property: {}",
                request.getProperty() != null ? request.getProperty().getPropertyId() : "unspecified");

        AiDiagnosisResponseDto response = advisorService.generateDiagnosis(request);
        return ResponseEntity.ok(response);
    }

    /**
     * Answers a tenant's natural-language financial question grounded in verified arithmetic.
     */
    @PostMapping({"/api/v1/finance/advisor/ask", "/api/v2/finance/advisor/ask"})
    public ResponseEntity<AiQnaResponseDto> answerQuestion(
            @Valid @RequestBody AiQnaRequestDto request
    ) {
        log.info("Received tenant financial Q&A inquiry.");

        AiQnaResponseDto response = advisorService.answerQuestion(request);
        return ResponseEntity.ok(response);
    }

    /**
     * Executes deterministic multi-scenario financial stress testing (-15% income, +10% rent, +20% utilities, compound).
     */
    @PostMapping({"/api/v1/finance/stress-test", "/api/v1/finance/advisor/stress-test", "/api/v2/finance/stress-test"})
    public ResponseEntity<HousingStressTestResponseDto> executeStressTest(
            @Valid @RequestBody HousingStressTestRequestDto request
    ) {
        log.info("Received housing financial stress test simulation request.");

        HousingStressTestResponseDto response = stressTestService.executeStressTest(request);
        return ResponseEntity.ok(response);
    }
}
