package com.ops.generator.service;

import com.ops.generator.config.GeneratorProperties;
import com.ops.generator.dto.CategoryBreakdown;
import com.ops.generator.dto.GenerationProfile;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Generates realistic synthetic CSV/JSON transaction reports, orphan {@code .tmp} files,
 * and pre-built {@code .zip} archives under the configured storage root directory.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StorageGeneratorService {

    private static final int MIN_REPORT_BYTES = 10 * 1024;
    private static final int MAX_REPORT_BYTES = 250 * 1024;
    private static final String[] CURRENCIES = {"USD", "EUR", "GBP", "INR"};
    private static final String[] TX_STATUSES = {"SETTLED", "CAPTURED", "REFUNDED", "PENDING_RECON"};

    private final GeneratorProperties properties;

    public Path getStorageRoot() {
        return Path.of(properties.getStorageRoot()).toAbsolutePath().normalize();
    }

    public Path getIncomingDir() {
        return getStorageRoot().resolve("incoming");
    }

    public Path getArchiveDir() {
        return getStorageRoot().resolve("archive");
    }

    /**
     * Ensures {@code ./storage/incoming} and {@code ./storage/archive} exist.
     */
    public void ensureDirectories() {
        try {
            Files.createDirectories(getIncomingDir());
            Files.createDirectories(getArchiveDir());
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to create storage directories under " + getStorageRoot(), e);
        }
    }

    /**
     * Generates realistic CSV and JSON transaction report files (10 KB - 250 KB) in {@code ./storage/incoming}.
     */
    public CategoryBreakdown generateIncomingReports(GenerationProfile profile, Instant referenceNow) {
        ensureDirectories();
        Path incomingDir = getIncomingDir();

        int total = profile.incomingFileCount();
        int staleCount = Math.round(total * (profile.staleIncomingPercentage() / 100.0f));
        int freshCount = total - staleCount;
        ThreadLocalRandom random = ThreadLocalRandom.current();

        for (int i = 0; i < total; i++) {
            boolean isStale = i < staleCount;
            boolean isCsv = (i % 2 == 0);
            String token = uniqueSuffix();
            int targetBytes = random.nextInt(MIN_REPORT_BYTES, MAX_REPORT_BYTES + 1);

            Path filePath;
            if (isCsv) {
                filePath = incomingDir.resolve("settlement_report_2026_" + token + ".csv");
                writeRealisticCsv(filePath, targetBytes, referenceNow, random);
            } else {
                filePath = incomingDir.resolve("payout_batch_" + token + ".json");
                writeRealisticJson(filePath, token, targetBytes, referenceNow, random);
            }

            Instant mtime = isStale
                    ? referenceNow.minus(random.nextLong(25 * 60L, 72 * 60L + 1), ChronoUnit.MINUTES)
                    : referenceNow;
            setLastModified(filePath, mtime);
        }

        log.info("Generated incoming reports in {}: total={}, staleEligibleForZip={}, freshProtected={}",
                incomingDir, total, staleCount, freshCount);

        Map<String, Long> details = new LinkedHashMap<>();
        details.put("staleBackdated25To72Hours", (long) staleCount);
        details.put("freshCurrentTimestamp", (long) freshCount);

        return new CategoryBreakdown(
                total,
                staleCount,
                freshCount,
                "lastModifiedTime backdated 25-72 hours",
                details
        );
    }

    /**
     * Generates orphan and fresh {@code .tmp} files in {@code ./storage/incoming}.
     */
    public CategoryBreakdown generateTmpFiles(GenerationProfile profile, Instant referenceNow) {
        ensureDirectories();
        Path incomingDir = getIncomingDir();
        ThreadLocalRandom random = ThreadLocalRandom.current();

        int orphanCount = profile.orphanTmpFileCount();
        int freshCount = profile.freshTmpFileCount();

        for (int i = 0; i < orphanCount; i++) {
            Path filePath = incomingDir.resolve("upload_chunk_" + uniqueSuffix() + ".tmp");
            writeTmpChunk(filePath, random.nextInt(2048, 32768), random);
            Instant mtime = referenceNow.minus(random.nextLong(3 * 60L, 12 * 60L + 1), ChronoUnit.MINUTES);
            setLastModified(filePath, mtime);
        }

        for (int i = 0; i < freshCount; i++) {
            Path filePath = incomingDir.resolve("upload_chunk_" + uniqueSuffix() + ".tmp");
            writeTmpChunk(filePath, random.nextInt(1024, 8192), random);
            Instant mtime = referenceNow.minus(10, ChronoUnit.MINUTES);
            setLastModified(filePath, mtime);
        }

        int total = orphanCount + freshCount;
        log.info("Generated incoming .tmp files in {}: total={}, orphanEligibleForDelete={}, freshProtected10Min={}",
                incomingDir, total, orphanCount, freshCount);

        Map<String, Long> details = new LinkedHashMap<>();
        details.put("orphanBackdated3To12Hours", (long) orphanCount);
        details.put("freshBackdated10Minutes", (long) freshCount);

        return new CategoryBreakdown(
                total,
                orphanCount,
                freshCount,
                ".tmp lastModifiedTime backdated 3-12 hours",
                details
        );
    }

    /**
     * Generates pre-built valid {@code .zip} archives in {@code ./storage/archive}.
     */
    public CategoryBreakdown generateArchiveZips(GenerationProfile profile, Instant referenceNow) {
        ensureDirectories();
        Path archiveDir = getArchiveDir();
        ThreadLocalRandom random = ThreadLocalRandom.current();

        int oldCount = profile.oldArchiveZipCount();
        int recentCount = profile.recentArchiveZipCount();

        for (int i = 0; i < oldCount; i++) {
            String token = uniqueSuffix();
            Path zipPath = archiveDir.resolve("settlement_archive_" + token + ".zip");
            writeDummyZip(zipPath, token, referenceNow, random);
            Instant mtime = referenceNow.minus(random.nextLong(35 * 24L * 60, 90 * 24L * 60 + 1), ChronoUnit.MINUTES);
            setLastModified(zipPath, mtime);
        }

        for (int i = 0; i < recentCount; i++) {
            String token = uniqueSuffix();
            Path zipPath = archiveDir.resolve("settlement_archive_" + token + ".zip");
            writeDummyZip(zipPath, token, referenceNow, random);
            Instant mtime = referenceNow.minus(5, ChronoUnit.DAYS);
            setLastModified(zipPath, mtime);
        }

        int total = oldCount + recentCount;
        log.info("Generated archive .zip files in {}: total={}, oldEligibleForPurge={}, recentProtected5Days={}",
                archiveDir, total, oldCount, recentCount);

        Map<String, Long> details = new LinkedHashMap<>();
        details.put("oldBackdated35To90Days", (long) oldCount);
        details.put("recentBackdated5Days", (long) recentCount);

        return new CategoryBreakdown(
                total,
                oldCount,
                recentCount,
                ".zip lastModifiedTime backdated 35-90 days",
                details
        );
    }

    /**
     * Deletes all regular files inside {@code ./storage/incoming} and {@code ./storage/archive}.
     *
     * @return two-element array {@code [incomingDeleted, archiveDeleted]}
     */
    public long[] clearStorage() {
        ensureDirectories();
        long incomingDeleted = deleteFilesInDirectory(getIncomingDir());
        long archiveDeleted = deleteFilesInDirectory(getArchiveDir());
        log.info("Cleared storage directories: incomingDeleted={}, archiveDeleted={}", incomingDeleted, archiveDeleted);
        return new long[]{incomingDeleted, archiveDeleted};
    }

    private long deleteFilesInDirectory(Path directory) {
        if (!Files.exists(directory)) {
            return 0;
        }
        long deleted = 0;
        try (Stream<Path> files = Files.list(directory)) {
            for (Path path : files.toList()) {
                if (Files.isRegularFile(path)) {
                    Files.deleteIfExists(path);
                    deleted++;
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to clear directory " + directory, e);
        }
        return deleted;
    }

    private void writeRealisticCsv(Path path, int targetBytes, Instant now, ThreadLocalRandom random) {
        StringBuilder sb = new StringBuilder(targetBytes + 256);
        sb.append("tx_id,merchant_id,currency,amount_cents,fee_cents,status,settled_at\n");
        int rowIndex = 1;
        while (sb.length() < targetBytes) {
            long amount = random.nextLong(100, 2_500_000);
            long fee = Math.max(15, amount / 50);
            String currency = CURRENCIES[random.nextInt(CURRENCIES.length)];
            String status = TX_STATUSES[random.nextInt(TX_STATUSES.length)];
            Instant settledAt = now.minus(random.nextLong(1, 7200), ChronoUnit.MINUTES);
            sb.append("tx_").append(rowIndex++).append('_').append(random.nextInt(100000, 999999))
                    .append(",mrc_").append(random.nextInt(1000, 9999))
                    .append(',').append(currency)
                    .append(',').append(amount)
                    .append(',').append(fee)
                    .append(',').append(status)
                    .append(',').append(settledAt)
                    .append('\n');
        }
        writeBytes(path, sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    private void writeRealisticJson(Path path, String batchToken, int targetBytes, Instant now, ThreadLocalRandom random) {
        StringBuilder sb = new StringBuilder(targetBytes + 256);
        sb.append("{\"batchId\":\"payout_").append(batchToken)
                .append("\",\"generatedAt\":\"").append(now)
                .append("\",\"records\":[");
        boolean first = true;
        int idx = 1;
        while (sb.length() < targetBytes - 4) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            String currency = CURRENCIES[random.nextInt(CURRENCIES.length)];
            long payoutCents = random.nextLong(1000, 9_500_000);
            sb.append("{\"seq\":").append(idx++)
                    .append(",\"payoutId\":\"po_").append(random.nextInt(100000, 999999))
                    .append("\",\"merchant\":\"mrc_").append(random.nextInt(1000, 9999))
                    .append("\",\"currency\":\"").append(currency)
                    .append("\",\"amountCents\":").append(payoutCents)
                    .append(",\"status\":\"DISPATCHED\"}");
        }
        sb.append("]}\n");
        writeBytes(path, sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    private void writeTmpChunk(Path path, int targetBytes, ThreadLocalRandom random) {
        byte[] buffer = new byte[targetBytes];
        random.nextBytes(buffer);
        String header = "# INCOMPLETE UPLOAD CHUNK - DO NOT PROCESS\n";
        byte[] headerBytes = header.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(headerBytes, 0, buffer, 0, Math.min(headerBytes.length, buffer.length));
        writeBytes(path, buffer);
    }

    private void writeDummyZip(Path zipPath, String token, Instant now, ThreadLocalRandom random) {
        try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(zipPath)))) {
            ZipEntry entry = new ZipEntry("settlement_report_" + token + ".csv");
            zos.putNextEntry(entry);
            StringBuilder csv = new StringBuilder(4096);
            csv.append("tx_id,merchant_id,amount_cents,status,archived_at\n");
            for (int i = 0; i < 60; i++) {
                csv.append("tx_arch_").append(i).append('_').append(random.nextInt(1000, 9999))
                        .append(",mrc_").append(random.nextInt(1000, 9999))
                        .append(',').append(random.nextLong(500, 500_000))
                        .append(",SETTLED,").append(now).append('\n');
            }
            zos.write(csv.toString().getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to write zip archive " + zipPath, e);
        }
    }

    private void writeBytes(Path path, byte[] bytes) {
        try {
            Files.write(path, bytes);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to write synthetic file " + path, e);
        }
    }

    private void setLastModified(Path path, Instant timestamp) {
        try {
            Files.setLastModifiedTime(path, FileTime.from(timestamp));
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to set lastModifiedTime on " + path, e);
        }
    }

    private String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
