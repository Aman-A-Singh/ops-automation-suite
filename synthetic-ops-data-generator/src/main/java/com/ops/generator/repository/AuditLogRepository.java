package com.ops.generator.repository;

import com.ops.generator.model.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;

/**
 * Repository for querying and managing {@link AuditLog} records.
 */
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    long countBySoftDeletedTrueAndDeletedAtBefore(Instant purgeCutoff);

    long countBySoftDeletedTrueAndDeletedAtGreaterThanEqual(Instant purgeCutoff);

    long countBySoftDeletedFalse();
}
