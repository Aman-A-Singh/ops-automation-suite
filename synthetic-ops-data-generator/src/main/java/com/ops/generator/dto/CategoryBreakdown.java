package com.ops.generator.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Map;

/**
 * Counts for a single data/file category split between items eligible for cleanup
 * and active/protected items that must remain untouched.
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record CategoryBreakdown(
        long total,
        long eligibleForCleanup,
        long protectedActive,
        String eligibilityRule,
        Map<String, Long> details
) {
    public CategoryBreakdown(long total, long eligibleForCleanup, long protectedActive, String eligibilityRule) {
        this(total, eligibleForCleanup, protectedActive, eligibilityRule, Map.of());
    }
}
