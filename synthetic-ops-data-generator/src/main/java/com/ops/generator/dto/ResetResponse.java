package com.ops.generator.dto;

import java.time.Instant;

/**
 * Summary returned by {@code DELETE /api/generator/reset}.
 */
public record ResetResponse(
        Instant timestamp,
        String storageRoot,
        long sessionsDeleted,
        long auditLogsDeleted,
        long incomingFilesDeleted,
        long archiveFilesDeleted
) {
}
