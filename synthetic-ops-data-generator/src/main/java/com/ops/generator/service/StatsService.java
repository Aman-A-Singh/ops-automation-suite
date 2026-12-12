package com.ops.generator.service;

import com.ops.generator.config.GeneratorProperties;
import com.ops.generator.dto.CategoryBreakdown;
import com.ops.generator.dto.StatsResponse;
import com.ops.generator.model.SessionStatus;
import com.ops.generator.repository.AuditLogRepository;
import com.ops.generator.repository.UserSessionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Inspects the live state of database tables and local storage directories,
 * categorizing items into Active/Protected vs. Eligible for Cleanup.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StatsService {

    private final GeneratorProperties properties;
    private final UserSessionRepository userSessionRepository;
    private final AuditLogRepository auditLogRepository;
    private final StorageGeneratorService storageGeneratorService;

    /**
     * Queries the database and scans {@code ./storage/incoming} and {@code ./storage/archive}
     * to compute live counts broken down by Active/Protected vs. Eligible for Cleanup.
     */
    @Transactional(readOnly = true)
    public StatsResponse collectStats() {
        storageGeneratorService.ensureDirectories();
        Instant now = Instant.now();
        GeneratorProperties.Thresholds thresholds = properties.getThresholds();

        CategoryBreakdown sessionStats = collectSessionStats(now, thresholds);
        CategoryBreakdown auditLogStats = collectAuditLogStats(now, thresholds);

        IncomingScanResult incomingScan = scanIncomingDirectory(now, thresholds);
        CategoryBreakdown archiveStats = scanArchiveDirectory(now, thresholds);

        long totalItems = sessionStats.total()
                + auditLogStats.total()
                + incomingScan.reports().total()
                + incomingScan.tmpFiles().total()
                + archiveStats.total();

        long totalEligible = sessionStats.eligibleForCleanup()
                + auditLogStats.eligibleForCleanup()
                + incomingScan.reports().eligibleForCleanup()
                + incomingScan.tmpFiles().eligibleForCleanup()
                + archiveStats.eligibleForCleanup();

        long totalProtected = sessionStats.protectedActive()
                + auditLogStats.protectedActive()
                + incomingScan.reports().protectedActive()
                + incomingScan.tmpFiles().protectedActive()
                + archiveStats.protectedActive();

        log.debug("Collected live stats: total={}, eligible={}, protected={}",
                totalItems, totalEligible, totalProtected);

        return new StatsResponse(
                now,
                storageGeneratorService.getStorageRoot().toString(),
                sessionStats,
                auditLogStats,
                incomingScan.reports(),
                incomingScan.tmpFiles(),
                archiveStats,
                totalItems,
                totalEligible,
                totalProtected
        );
    }

    private CategoryBreakdown collectSessionStats(Instant now, GeneratorProperties.Thresholds thresholds) {
        Instant cutoff = now.minus(thresholds.getSessionExpiredDays(), ChronoUnit.DAYS);
        long eligible = userSessionRepository.countByExpiresAtBefore(cutoff);
        long protectedActive = userSessionRepository.countByExpiresAtGreaterThanEqual(cutoff);
        long total = eligible + protectedActive;

        Map<String, Long> details = new LinkedHashMap<>();
        details.put("statusACTIVE", userSessionRepository.countByStatus(SessionStatus.ACTIVE));
        details.put("statusEXPIRED", userSessionRepository.countByStatus(SessionStatus.EXPIRED));
        details.put("statusREVOKED", userSessionRepository.countByStatus(SessionStatus.REVOKED));

        return new CategoryBreakdown(
                total,
                eligible,
                protectedActive,
                "expires_at < now - " + thresholds.getSessionExpiredDays() + "d",
                details
        );
    }

    private CategoryBreakdown collectAuditLogStats(Instant now, GeneratorProperties.Thresholds thresholds) {
        Instant cutoff = now.minus(thresholds.getAuditLogPurgeDays(), ChronoUnit.DAYS);
        long eligibleStale = auditLogRepository.countBySoftDeletedTrueAndDeletedAtBefore(cutoff);
        long protectedRecentSoftDeleted = auditLogRepository.countBySoftDeletedTrueAndDeletedAtGreaterThanEqual(cutoff);
        long protectedNonDeleted = auditLogRepository.countBySoftDeletedFalse();
        long protectedTotal = protectedRecentSoftDeleted + protectedNonDeleted;
        long total = eligibleStale + protectedTotal;

        Map<String, Long> details = new LinkedHashMap<>();
        details.put("recentSoftDeletedProtected", protectedRecentSoftDeleted);
        details.put("activeNotSoftDeleted", protectedNonDeleted);

        return new CategoryBreakdown(
                total,
                eligibleStale,
                protectedTotal,
                "soft_deleted=true AND deleted_at < now - " + thresholds.getAuditLogPurgeDays() + "d",
                details
        );
    }

    private IncomingScanResult scanIncomingDirectory(Instant now, GeneratorProperties.Thresholds thresholds) {
        Path incomingDir = storageGeneratorService.getIncomingDir();
        Instant reportCutoff = now.minus(thresholds.getIncomingArchiveHours(), ChronoUnit.HOURS);
        Instant tmpCutoff = now.minus(thresholds.getOrphanTmpMinutes(), ChronoUnit.MINUTES);

        long eligibleReports = 0;
        long protectedReports = 0;
        long eligibleTmp = 0;
        long protectedTmp = 0;

        try (Stream<Path> files = Files.list(incomingDir)) {
            for (Path path : files.toList()) {
                if (!Files.isRegularFile(path)) {
                    continue;
                }
                String fileName = path.getFileName().toString().toLowerCase();
                Instant lastModified = Files.getLastModifiedTime(path).toInstant();

                if (fileName.endsWith(".tmp")) {
                    if (lastModified.isBefore(tmpCutoff)) {
                        eligibleTmp++;
                    } else {
                        protectedTmp++;
                    }
                } else {
                    if (lastModified.isBefore(reportCutoff)) {
                        eligibleReports++;
                    } else {
                        protectedReports++;
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to scan incoming directory " + incomingDir, e);
        }

        CategoryBreakdown reports = new CategoryBreakdown(
                eligibleReports + protectedReports,
                eligibleReports,
                protectedReports,
                "non-.tmp lastModifiedTime < now - " + thresholds.getIncomingArchiveHours() + "h"
        );

        CategoryBreakdown tmpFiles = new CategoryBreakdown(
                eligibleTmp + protectedTmp,
                eligibleTmp,
                protectedTmp,
                ".tmp lastModifiedTime < now - " + thresholds.getOrphanTmpMinutes() + "m"
        );

        return new IncomingScanResult(reports, tmpFiles);
    }

    private CategoryBreakdown scanArchiveDirectory(Instant now, GeneratorProperties.Thresholds thresholds) {
        Path archiveDir = storageGeneratorService.getArchiveDir();
        Instant archiveCutoff = now.minus(thresholds.getArchivePurgeDays(), ChronoUnit.DAYS);

        long eligibleZips = 0;
        long protectedZips = 0;

        try (Stream<Path> files = Files.list(archiveDir)) {
            for (Path path : files.toList()) {
                if (!Files.isRegularFile(path)) {
                    continue;
                }
                Instant lastModified = Files.getLastModifiedTime(path).toInstant();
                if (lastModified.isBefore(archiveCutoff)) {
                    eligibleZips++;
                } else {
                    protectedZips++;
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to scan archive directory " + archiveDir, e);
        }

        return new CategoryBreakdown(
                eligibleZips + protectedZips,
                eligibleZips,
                protectedZips,
                "archive file lastModifiedTime < now - " + thresholds.getArchivePurgeDays() + "d"
        );
    }

    private record IncomingScanResult(CategoryBreakdown reports, CategoryBreakdown tmpFiles) {
    }
}
