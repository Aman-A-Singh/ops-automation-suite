package com.ops.generator.dto;

import com.ops.generator.config.GeneratorProperties;

/**
 * Resolved simulation profile for a single generator execution.
 */
public record GenerationProfile(
        int batchSize,
        int sessionCount,
        int expiredSessionPercentage,
        int auditLogCount,
        int staleSoftDeletedPercentage,
        int incomingFileCount,
        int staleIncomingPercentage,
        int orphanTmpFileCount,
        int freshTmpFileCount,
        int oldArchiveZipCount,
        int recentArchiveZipCount
) {
    /**
     * Merges default {@link GeneratorProperties} with optional REST overrides.
     */
    public static GenerationProfile from(GeneratorProperties props, GeneratorRunRequest override) {
        if (override == null) {
            return new GenerationProfile(
                    props.getBatchSize(),
                    props.getSessionCount(),
                    props.getExpiredSessionPercentage(),
                    props.getAuditLogCount(),
                    props.getStaleSoftDeletedPercentage(),
                    props.getIncomingFileCount(),
                    props.getStaleIncomingPercentage(),
                    props.getOrphanTmpFileCount(),
                    props.getFreshTmpFileCount(),
                    props.getOldArchiveZipCount(),
                    props.getRecentArchiveZipCount()
            );
        }
        return new GenerationProfile(
                props.getBatchSize(),
                valueOrDefault(override.getSessionCount(), props.getSessionCount()),
                valueOrDefault(override.getExpiredSessionPercentage(), props.getExpiredSessionPercentage()),
                valueOrDefault(override.getAuditLogCount(), props.getAuditLogCount()),
                valueOrDefault(override.getStaleSoftDeletedPercentage(), props.getStaleSoftDeletedPercentage()),
                valueOrDefault(override.getIncomingFileCount(), props.getIncomingFileCount()),
                valueOrDefault(override.getStaleIncomingPercentage(), props.getStaleIncomingPercentage()),
                valueOrDefault(override.getOrphanTmpFileCount(), props.getOrphanTmpFileCount()),
                valueOrDefault(override.getFreshTmpFileCount(), props.getFreshTmpFileCount()),
                valueOrDefault(override.getOldArchiveZipCount(), props.getOldArchiveZipCount()),
                valueOrDefault(override.getRecentArchiveZipCount(), props.getRecentArchiveZipCount())
        );
    }

    /**
     * Builds a lightweight profile from drip-mode settings while inheriting percentages.
     */
    public static GenerationProfile fromDripMode(GeneratorProperties props) {
        GeneratorProperties.DripMode drip = props.getDripMode();
        return new GenerationProfile(
                props.getBatchSize(),
                drip.getSessionCount(),
                props.getExpiredSessionPercentage(),
                drip.getAuditLogCount(),
                props.getStaleSoftDeletedPercentage(),
                drip.getIncomingFileCount(),
                props.getStaleIncomingPercentage(),
                drip.getOrphanTmpFileCount(),
                drip.getFreshTmpFileCount(),
                drip.getOldArchiveZipCount(),
                drip.getRecentArchiveZipCount()
        );
    }

    private static int valueOrDefault(Integer override, int fallback) {
        return override != null ? override : fallback;
    }
}
