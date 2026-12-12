package com.ops.generator.dto;

import java.time.Instant;

/**
 * Response returned after executing synthetic data generation.
 */
public record GeneratorRunResponse(
        Instant timestamp,
        String mode,
        long durationMs,
        String storageRoot,
        GenerationProfile profileUsed,
        CategoryBreakdown userSessions,
        CategoryBreakdown auditLogs,
        CategoryBreakdown incomingReports,
        CategoryBreakdown incomingTmpFiles,
        CategoryBreakdown archiveZips,
        long totalGenerated,
        long totalEligibleForCleanup,
        long totalProtected
) {
}
