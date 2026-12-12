package com.ops.generator.service;

import com.ops.generator.config.GeneratorProperties;
import com.ops.generator.dto.CategoryBreakdown;
import com.ops.generator.dto.GenerationProfile;
import com.ops.generator.dto.GeneratorRunRequest;
import com.ops.generator.dto.GeneratorRunResponse;
import com.ops.generator.dto.ResetResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Coordinates end-to-end synthetic data generation across database tables and local storage,
 * as well as full environment resets.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DataGeneratorService {

    private final GeneratorProperties properties;
    private final DatabaseGeneratorService databaseGeneratorService;
    private final StorageGeneratorService storageGeneratorService;

    /**
     * Runs synthetic data generation using default configuration merged with optional overrides.
     */
    public GeneratorRunResponse run(GeneratorRunRequest request, String mode) {
        GenerationProfile profile = GenerationProfile.from(properties, request);
        return executeProfile(profile, mode);
    }

    /**
     * Runs a lightweight drip-mode generation batch.
     */
    public GeneratorRunResponse runDrip() {
        GenerationProfile profile = GenerationProfile.fromDripMode(properties);
        return executeProfile(profile, "DRIP");
    }

    /**
     * Executes the provided resolved {@link GenerationProfile} and logs a formatted summary table.
     */
    public GeneratorRunResponse executeProfile(GenerationProfile profile, String mode) {
        long startNanos = System.nanoTime();
        Instant now = Instant.now();

        log.info("Starting synthetic data generation: mode={}, sessionCount={}, auditLogCount={}, incomingFileCount={}, orphanTmp={}, oldZip={}",
                mode, profile.sessionCount(), profile.auditLogCount(),
                profile.incomingFileCount(), profile.orphanTmpFileCount(), profile.oldArchiveZipCount());

        CategoryBreakdown sessions = databaseGeneratorService.generateUserSessions(profile, now);
        CategoryBreakdown auditLogs = databaseGeneratorService.generateAuditLogs(profile, now);
        CategoryBreakdown incomingReports = storageGeneratorService.generateIncomingReports(profile, now);
        CategoryBreakdown tmpFiles = storageGeneratorService.generateTmpFiles(profile, now);
        CategoryBreakdown archiveZips = storageGeneratorService.generateArchiveZips(profile, now);

        long totalGenerated = sessions.total()
                + auditLogs.total()
                + incomingReports.total()
                + tmpFiles.total()
                + archiveZips.total();

        long totalEligible = sessions.eligibleForCleanup()
                + auditLogs.eligibleForCleanup()
                + incomingReports.eligibleForCleanup()
                + tmpFiles.eligibleForCleanup()
                + archiveZips.eligibleForCleanup();

        long totalProtected = sessions.protectedActive()
                + auditLogs.protectedActive()
                + incomingReports.protectedActive()
                + tmpFiles.protectedActive()
                + archiveZips.protectedActive();

        long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;

        GeneratorRunResponse response = new GeneratorRunResponse(
                now,
                mode,
                durationMs,
                storageGeneratorService.getStorageRoot().toString(),
                profile,
                sessions,
                auditLogs,
                incomingReports,
                tmpFiles,
                archiveZips,
                totalGenerated,
                totalEligible,
                totalProtected
        );

        logSummaryTable(response);
        return response;
    }

    /**
     * Wipes all database tables and removes all generated files from {@code ./storage/incoming}
     * and {@code ./storage/archive}.
     */
    public ResetResponse resetAll() {
        long[] dbCounts = databaseGeneratorService.resetTables();
        long[] storageCounts = storageGeneratorService.clearStorage();

        return new ResetResponse(
                Instant.now(),
                storageGeneratorService.getStorageRoot().toString(),
                dbCounts[0],
                dbCounts[1],
                storageCounts[0],
                storageCounts[1]
        );
    }

    private void logSummaryTable(GeneratorRunResponse r) {
        String table = """
                
                +----------------------------------+---------+----------+-----------+------------------------------------------------------+
                | Category                         |   Total | Eligible | Protected | Eligibility Rule                                     |
                +----------------------------------+---------+----------+-----------+------------------------------------------------------+
                | DB: user_sessions                | %7d | %8d | %9d | %-52s |
                | DB: audit_logs                   | %7d | %8d | %9d | %-52s |
                | FS: incoming reports (.csv/json) | %7d | %8d | %9d | %-52s |
                | FS: incoming temp (.tmp)         | %7d | %8d | %9d | %-52s |
                | FS: archive bundles (.zip)       | %7d | %8d | %9d | %-52s |
                +----------------------------------+---------+----------+-----------+------------------------------------------------------+
                | TOTAL (%-10s / %5d ms)    | %7d | %8d | %9d | Storage: %-43s |
                +----------------------------------+---------+----------+-----------+------------------------------------------------------+"""
                .formatted(
                        r.userSessions().total(), r.userSessions().eligibleForCleanup(), r.userSessions().protectedActive(), r.userSessions().eligibilityRule(),
                        r.auditLogs().total(), r.auditLogs().eligibleForCleanup(), r.auditLogs().protectedActive(), r.auditLogs().eligibilityRule(),
                        r.incomingReports().total(), r.incomingReports().eligibleForCleanup(), r.incomingReports().protectedActive(), r.incomingReports().eligibilityRule(),
                        r.incomingTmpFiles().total(), r.incomingTmpFiles().eligibleForCleanup(), r.incomingTmpFiles().protectedActive(), r.incomingTmpFiles().eligibilityRule(),
                        r.archiveZips().total(), r.archiveZips().eligibleForCleanup(), r.archiveZips().protectedActive(), r.archiveZips().eligibilityRule(),
                        r.mode(), r.durationMs(), r.totalGenerated(), r.totalEligibleForCleanup(), r.totalProtected(),
                        truncate(r.storageRoot(), 43)
                );
        log.info("Generation complete:{}", table);
    }

    private static String truncate(String value, int maxLen) {
        if (value == null || value.length() <= maxLen) {
            return value;
        }
        return "..." + value.substring(value.length() - (maxLen - 3));
    }
}
