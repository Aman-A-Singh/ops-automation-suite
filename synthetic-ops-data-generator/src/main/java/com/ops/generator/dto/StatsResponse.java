package com.ops.generator.dto;

import java.time.Instant;

/**
 * Live inventory response returned by {@code GET /api/generator/stats}.
 */
public record StatsResponse(
        Instant timestamp,
        String storageRoot,
        CategoryBreakdown userSessions,
        CategoryBreakdown auditLogs,
        CategoryBreakdown incomingReports,
        CategoryBreakdown incomingTmpFiles,
        CategoryBreakdown archiveZips,
        long totalItems,
        long totalEligibleForCleanup,
        long totalProtected
) {
}
