package com.ops.generator.controller;

import com.ops.generator.dto.GeneratorRunRequest;
import com.ops.generator.dto.GeneratorRunResponse;
import com.ops.generator.dto.ResetResponse;
import com.ops.generator.dto.StatsResponse;
import com.ops.generator.service.DataGeneratorService;
import com.ops.generator.service.StatsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST control and verification endpoints for synthetic data generation,
 * live cleanup accuracy verification, and environment resets.
 */
@RestController
@RequestMapping("/api/generator")
@RequiredArgsConstructor
public class GeneratorController {

    private final DataGeneratorService dataGeneratorService;
    private final StatsService statsService;

    /**
     * Executes synthetic data generation with optional per-request parameter overrides.
     */
    @PostMapping("/run")
    public ResponseEntity<GeneratorRunResponse> runGenerator(
            @RequestBody(required = false) @Valid GeneratorRunRequest request) {
        return ResponseEntity.ok(dataGeneratorService.run(request, "REST_API"));
    }

    /**
     * Reports live database and filesystem counts categorized into
     * Active/Protected vs. Eligible for Cleanup.
     */
    @GetMapping("/stats")
    public ResponseEntity<StatsResponse> getStats() {
        return ResponseEntity.ok(statsService.collectStats());
    }

    /**
     * Wipes all database tables and deletes all generated files under {@code ./storage}.
     */
    @DeleteMapping("/reset")
    public ResponseEntity<ResetResponse> reset() {
        return ResponseEntity.ok(dataGeneratorService.resetAll());
    }
}
