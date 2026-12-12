package com.ops.generator.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Optional JSON payload for {@code POST /api/generator/run} to override
 * default simulation profile settings configured in {@code application.yml}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GeneratorRunRequest {

    @Min(0)
    private Integer sessionCount;

    @Min(0)
    @Max(100)
    private Integer expiredSessionPercentage;

    @Min(0)
    private Integer auditLogCount;

    @Min(0)
    @Max(100)
    private Integer staleSoftDeletedPercentage;

    @Min(0)
    private Integer incomingFileCount;

    @Min(0)
    @Max(100)
    private Integer staleIncomingPercentage;

    @Min(0)
    private Integer orphanTmpFileCount;

    @Min(0)
    private Integer freshTmpFileCount;

    @Min(0)
    private Integer oldArchiveZipCount;

    @Min(0)
    private Integer recentArchiveZipCount;
}
