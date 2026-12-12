package com.ops.generator.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Externalized configuration properties for synthetic operations data generation.
 * Bound to {@code generator.*} in {@code application.yml}.
 */
@Data
@Validated
@ConfigurationProperties(prefix = "generator")
public class GeneratorProperties {

    /**
     * Whether to execute synthetic generation automatically on application startup.
     */
    private boolean autoRunOnStartup = true;

    /**
     * Root directory for generated incoming and archive storage artifacts.
     */
    @NotBlank
    private String storageRoot = "./storage";

    /**
     * JDBC/JPA batch size used when inserting database records.
     */
    @Min(1)
    @Max(5000)
    private int batchSize = 500;

    /**
     * Total user_sessions rows to insert per generation run.
     */
    @Min(0)
    private int sessionCount = 5000;

    /**
     * Percentage of generated user_sessions backdated 8-45 days ago (eligible for cleanup).
     */
    @Min(0)
    @Max(100)
    private int expiredSessionPercentage = 70;

    /**
     * Total audit_logs rows to insert per generation run.
     */
    @Min(0)
    private int auditLogCount = 3000;

    /**
     * Percentage of generated audit_logs soft-deleted 31-90 days ago (eligible for purge).
     */
    @Min(0)
    @Max(100)
    private int staleSoftDeletedPercentage = 60;

    /**
     * Number of realistic CSV/JSON transaction report files created in incoming storage.
     */
    @Min(0)
    private int incomingFileCount = 40;

    /**
     * Percentage of incoming report files backdated 25-72 hours (eligible for zip archiving).
     */
    @Min(0)
    @Max(100)
    private int staleIncomingPercentage = 65;

    /**
     * Number of orphan .tmp files backdated 3-12 hours (eligible for immediate deletion).
     */
    @Min(0)
    private int orphanTmpFileCount = 15;

    /**
     * Number of fresh .tmp files backdated only 10 minutes (protected from deletion).
     */
    @Min(0)
    private int freshTmpFileCount = 5;

    /**
     * Number of old .zip archives backdated 35-90 days (eligible for archive purge).
     */
    @Min(0)
    private int oldArchiveZipCount = 10;

    /**
     * Number of recent .zip archives backdated 5 days (protected from archive purge).
     */
    @Min(0)
    private int recentArchiveZipCount = 5;

    @Valid
    private DripMode dripMode = new DripMode();

    @Valid
    private Thresholds thresholds = new Thresholds();

    @Data
    public static class DripMode {
        /**
         * Enables scheduled trickle-feed generation simulating live production traffic.
         */
        private boolean enabled = false;

        /**
         * Spring cron expression for continuous drip execution.
         */
        @NotBlank
        private String cron = "0 */2 * * * *";

        @Min(0)
        private int sessionCount = 25;

        @Min(0)
        private int auditLogCount = 15;

        @Min(0)
        private int incomingFileCount = 3;

        @Min(0)
        private int orphanTmpFileCount = 1;

        @Min(0)
        private int freshTmpFileCount = 1;

        @Min(0)
        private int oldArchiveZipCount = 1;

        @Min(0)
        private int recentArchiveZipCount = 0;
    }

    @Data
    public static class Thresholds {
        /**
         * Age in days beyond which an expired session is considered eligible for cleanup.
         */
        @Min(0)
        private int sessionExpiredDays = 7;

        /**
         * Age in days beyond which a soft-deleted audit log is eligible for purge.
         */
        @Min(1)
        private int auditLogPurgeDays = 30;

        /**
         * Age in hours beyond which an incoming report file is eligible for archiving.
         */
        @Min(1)
        private int incomingArchiveHours = 24;

        /**
         * Age in minutes beyond which a .tmp file is considered orphaned and eligible for deletion.
         */
        @Min(1)
        private int orphanTmpMinutes = 60;

        /**
         * Age in days beyond which an archive .zip file is eligible for purge.
         */
        @Min(1)
        private int archivePurgeDays = 30;
    }
}
