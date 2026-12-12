package com.ops.generator.service;

import com.ops.generator.dto.CategoryBreakdown;
import com.ops.generator.dto.GenerationProfile;
import com.ops.generator.model.AuditLog;
import com.ops.generator.model.SessionStatus;
import com.ops.generator.model.UserSession;
import com.ops.generator.repository.AuditLogRepository;
import com.ops.generator.repository.UserSessionRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Generates and batch-inserts synthetic {@link UserSession} and {@link AuditLog} records
 * using JPA/Hibernate JDBC batching.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DatabaseGeneratorService {

    private static final List<String> ACTORS = List.of(
            "svc-billing", "svc-settlement", "api-gateway", "admin@ops.internal",
            "payout-worker", "auth-service", "recon-engine", "compliance-bot"
    );

    private static final List<String> ACTIONS = List.of(
            "PAYOUT_BATCH_DISPATCHED", "SESSION_TOKEN_ISSUED", "SESSION_REVOKED",
            "SETTLEMENT_RECONCILED", "MERCHANT_LIMIT_UPDATED", "LEDGER_EXPORT_CREATED",
            "WEBHOOK_RETRY_EXHAUSTED", "ARCHIVE_MANIFEST_SIGNED"
    );

    private static final List<String> REGIONS = List.of("us-east-1", "us-west-2", "eu-west-1", "ap-south-1");

    private final UserSessionRepository userSessionRepository;
    private final AuditLogRepository auditLogRepository;

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Batch-inserts synthetic user sessions according to the provided simulation profile.
     */
    @Transactional
    public CategoryBreakdown generateUserSessions(GenerationProfile profile, Instant referenceNow) {
        int total = profile.sessionCount();
        int expiredCount = Math.round(total * (profile.expiredSessionPercentage() / 100.0f));
        int activeCount = total - expiredCount;
        int batchSize = Math.max(1, profile.batchSize());

        ThreadLocalRandom random = ThreadLocalRandom.current();

        for (int i = 0; i < total; i++) {
            boolean isExpired = i < expiredCount;
            UserSession session = buildUserSession(isExpired, referenceNow, random);
            entityManager.persist(session);

            if ((i + 1) % batchSize == 0) {
                entityManager.flush();
                entityManager.clear();
            }
        }
        entityManager.flush();
        entityManager.clear();

        log.info("Inserted user_sessions batch: total={}, eligibleExpired={}, protectedActive={}",
                total, expiredCount, activeCount);

        Map<String, Long> details = new LinkedHashMap<>();
        details.put("expiredBackdated8To45Days", (long) expiredCount);
        details.put("activeFuture1To7Days", (long) activeCount);

        return new CategoryBreakdown(
                total,
                expiredCount,
                activeCount,
                "expires_at backdated 8-45 days ago",
                details
        );
    }

    /**
     * Batch-inserts synthetic audit logs split across stale soft-deleted,
     * recent soft-deleted, and active non-deleted records.
     */
    @Transactional
    public CategoryBreakdown generateAuditLogs(GenerationProfile profile, Instant referenceNow) {
        int total = profile.auditLogCount();
        int staleSoftDeletedCount = Math.round(total * (profile.staleSoftDeletedPercentage() / 100.0f));
        int remaining = total - staleSoftDeletedCount;
        int recentSoftDeletedCount = remaining / 2;
        int nonDeletedCount = remaining - recentSoftDeletedCount;
        int batchSize = Math.max(1, profile.batchSize());

        ThreadLocalRandom random = ThreadLocalRandom.current();

        for (int i = 0; i < total; i++) {
            AuditLog auditLog;
            if (i < staleSoftDeletedCount) {
                auditLog = buildStaleSoftDeletedAuditLog(referenceNow, random);
            } else if (i < staleSoftDeletedCount + recentSoftDeletedCount) {
                auditLog = buildRecentSoftDeletedAuditLog(referenceNow, random);
            } else {
                auditLog = buildActiveAuditLog(referenceNow, random);
            }

            entityManager.persist(auditLog);

            if ((i + 1) % batchSize == 0) {
                entityManager.flush();
                entityManager.clear();
            }
        }
        entityManager.flush();
        entityManager.clear();

        long protectedCount = (long) recentSoftDeletedCount + nonDeletedCount;
        log.info("Inserted audit_logs batch: total={}, eligibleStaleSoftDeleted={}, protectedRecentSoftDeleted={}, protectedActive={}",
                total, staleSoftDeletedCount, recentSoftDeletedCount, nonDeletedCount);

        Map<String, Long> details = new LinkedHashMap<>();
        details.put("staleSoftDeleted31To90Days", (long) staleSoftDeletedCount);
        details.put("recentSoftDeleted1To15Days", (long) recentSoftDeletedCount);
        details.put("activeNotDeleted", (long) nonDeletedCount);

        return new CategoryBreakdown(
                total,
                staleSoftDeletedCount,
                protectedCount,
                "soft_deleted=true, deleted_at 31-90 days ago",
                details
        );
    }

    /**
     * Deletes all rows from {@code user_sessions} and {@code audit_logs}.
     *
     * @return two-element array {@code [sessionsDeleted, auditLogsDeleted]}
     */
    @Transactional
    public long[] resetTables() {
        long sessionsCount = userSessionRepository.count();
        long auditLogsCount = auditLogRepository.count();

        userSessionRepository.deleteAllInBatch();
        auditLogRepository.deleteAllInBatch();
        entityManager.flush();
        entityManager.clear();

        log.info("Wiped database tables: user_sessions={}, audit_logs={}", sessionsCount, auditLogsCount);
        return new long[]{sessionsCount, auditLogsCount};
    }

    private UserSession buildUserSession(boolean isExpired, Instant now, ThreadLocalRandom random) {
        String id = UUID.randomUUID().toString();
        String userId = String.format("usr_%06d", random.nextInt(1, 250_000));
        String tokenHash = sha256Hex(id + ":" + userId + ":" + random.nextLong());
        String ipAddress = String.format("%d.%d.%d.%d",
                random.nextBoolean() ? 10 : 172,
                random.nextInt(16, 250),
                random.nextInt(1, 254),
                random.nextInt(1, 254));

        Instant expiresAt;
        Instant createdAt;
        SessionStatus status;

        if (isExpired) {
            long minutesAgo = random.nextLong(8L * 24 * 60, 45L * 24 * 60 + 1);
            expiresAt = now.minus(minutesAgo, ChronoUnit.MINUTES);
            long sessionLifetimeHours = random.nextLong(1, 24 * 7);
            createdAt = expiresAt.minus(sessionLifetimeHours, ChronoUnit.HOURS);

            int roll = random.nextInt(100);
            if (roll < 80) {
                status = SessionStatus.EXPIRED;
            } else if (roll < 90) {
                status = SessionStatus.REVOKED;
            } else {
                status = SessionStatus.ACTIVE;
            }
        } else {
            long minutesAhead = random.nextLong(24 * 60, 7L * 24 * 60 + 1);
            expiresAt = now.plus(minutesAhead, ChronoUnit.MINUTES);
            long createdHoursAgo = random.nextLong(1, 72);
            createdAt = now.minus(createdHoursAgo, ChronoUnit.HOURS);
            status = SessionStatus.ACTIVE;
        }

        return UserSession.builder()
                .id(id)
                .userId(userId)
                .tokenHash(tokenHash)
                .ipAddress(ipAddress)
                .createdAt(createdAt)
                .expiresAt(expiresAt)
                .status(status)
                .isNew(true)
                .build();
    }

    private AuditLog buildStaleSoftDeletedAuditLog(Instant now, ThreadLocalRandom random) {
        long deletedMinutesAgo = random.nextLong(31L * 24 * 60, 90L * 24 * 60 + 1);
        Instant deletedAt = now.minus(deletedMinutesAgo, ChronoUnit.MINUTES);
        Instant createdAt = deletedAt.minus(random.nextLong(1, 30 * 24), ChronoUnit.HOURS);
        return buildAuditLog(true, deletedAt, createdAt, random);
    }

    private AuditLog buildRecentSoftDeletedAuditLog(Instant now, ThreadLocalRandom random) {
        long deletedMinutesAgo = random.nextLong(24 * 60, 15L * 24 * 60 + 1);
        Instant deletedAt = now.minus(deletedMinutesAgo, ChronoUnit.MINUTES);
        Instant createdAt = deletedAt.minus(random.nextLong(1, 30 * 24), ChronoUnit.HOURS);
        return buildAuditLog(true, deletedAt, createdAt, random);
    }

    private AuditLog buildActiveAuditLog(Instant now, ThreadLocalRandom random) {
        Instant createdAt = now.minus(random.nextLong(1, 60L * 24), ChronoUnit.HOURS);
        return buildAuditLog(false, null, createdAt, random);
    }

    private AuditLog buildAuditLog(boolean softDeleted, Instant deletedAt, Instant createdAt, ThreadLocalRandom random) {
        String actor = ACTORS.get(random.nextInt(ACTORS.size()));
        String action = ACTIONS.get(random.nextInt(ACTIONS.size()));
        String region = REGIONS.get(random.nextInt(REGIONS.size()));
        String traceId = UUID.randomUUID().toString().substring(0, 12);
        long amountCents = random.nextLong(500, 5_000_000);
        String payload = String.format(
                "{\"traceId\":\"%s\",\"region\":\"%s\",\"merchantId\":\"mrc_%05d\",\"amountCents\":%d,\"result\":\"SUCCESS\"}",
                traceId, region, random.nextInt(1, 9999), amountCents
        );

        return AuditLog.builder()
                .actor(actor)
                .action(action)
                .payload(payload)
                .softDeleted(softDeleted)
                .deletedAt(deletedAt)
                .createdAt(createdAt)
                .build();
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }
}
