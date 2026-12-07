package com.safesasti.app.model;

/**
 * Defines the progressive reporting restriction policy
 * under the Reporter Conduct Management System (RCMS).
 *
 * Reporting restrictions are intended to regulate emergency
 * reporting activity and prevent system misuse.
 *
 * Firestore Security Rules must independently enforce
 * these thresholds and cooldown durations.
 *
 * Reporting restrictions do not affect authentication,
 * notification reception, or Rescue Beacon functionality.
 */
public final class ReportRateLimit {
    private static final int[] INACTIVITY_SECONDS = {
            60, 180, 300, 600, 900, 1200, 1800, 2700, 3600, 86400
    };

    public static long getInactivityResetSeconds(int reportsUsed) {
        if (reportsUsed < 1 || reportsUsed > INACTIVITY_SECONDS.length) {
            throw new IllegalArgumentException("Invalid report count");
        }
        return INACTIVITY_SECONDS[reportsUsed - 1];
    }

    public static long readInactivityResetSeconds(int reportsUsed, boolean present, Object value) {
        if (!present) {
            return RECOVERY_PERIOD / 1000L;
        }
        long expected = getInactivityResetSeconds(reportsUsed);
        if (!(value instanceof Long) || (Long) value != expected) {
            throw new IllegalArgumentException("Invalid inactivity reset duration");
        }
        return expected;
    }

    public static boolean hasInactivityExpired(long now, long lastReportAt, long resetSeconds) {
        return lastReportAt > 0 && now >= lastReportAt + resetSeconds * 1000L;
    }


    // ============================================================
    // TIME CONSTANTS
    // ============================================================

    private static final long MINUTE_MS = 60_000L;


    // ============================================================
    // REPORTING COOLDOWN DURATIONS
    // ============================================================

    /**
     * One-minute cooldown triggered by the third accepted report.
     */
    public static final long CAUTION_COOLDOWN =
            MINUTE_MS;

    /**
     * Three-minute cooldown triggered by the sixth accepted report.
     */
    public static final long FLAGGED_COOLDOWN =
            3 * MINUTE_MS;

    /**
     * Five-minute cooldown triggered by the eighth accepted report.
     */
    public static final long RESTRICTED_COOLDOWN =
            5 * MINUTE_MS;

    /**
     * Ten-minute cooldown triggered by the ninth accepted report.
     *
     * This is a temporary cooldown, not a full 24-hour suspension.
     */
    public static final long SUSPENDED_COOLDOWN =
            10 * MINUTE_MS;

    /**
     * Full 24-hour reporting suspension triggered by the
     * tenth accepted report.
     */
    public static final long FULL_SUSPENSION =
            24 * 60 * MINUTE_MS;

    /**
     * Required inactivity period before the temporary
     * reporting cycle becomes eligible for recovery.
     *
     * Recovery does not reset permanent reporting statistics.
     */
    public static final long RECOVERY_PERIOD =
            24 * 60 * MINUTE_MS;


    // ============================================================
    // CONSTRUCTOR
    // ============================================================

    /**
     * Prevents instantiation of this policy utility class.
     */
    private ReportRateLimit() {

        // Prevent instantiation.
    }


    // ============================================================
    // CONDUCT CLASSIFICATION POLICY
    // ============================================================

    /**
     * Determines the conduct status based on the number
     * of successfully submitted reports in the current cycle.
     *
     * Conduct classifications represent operational reporting
     * levels and do not independently indicate an active cooldown.
     *
     * @param reportsUsed Accepted report count in the current cycle.
     * @return Corresponding reporting conduct classification.
     */
    public static ConductStatus getStatus(int reportsUsed) {

        // Level 4: Suspended.
        if (reportsUsed >= 9) {

            return ConductStatus.SUSPENDED;
        }

        // Level 3: Restricted.
        if (reportsUsed >= 8) {

            return ConductStatus.RESTRICTED;
        }

        // Level 2: Flagged.
        if (reportsUsed >= 6) {

            return ConductStatus.FLAGGED;
        }

        // Level 1: Cautioned.
        if (reportsUsed >= 3) {

            return ConductStatus.CAUTIONED;
        }

        // Level 0: Good Standing.
        return ConductStatus.GOOD_STANDING;
    }


    // ============================================================
    // REPORTING COOLDOWN POLICY
    // ============================================================

    /**
     * Determines the cooldown duration triggered by a
     * successfully accepted emergency report.
     *
     * Only specific reporting thresholds trigger a new
     * cooldown or full reporting suspension.
     *
     * Blocked attempts and unsuccessful report submissions
     * must not increment the reporting cycle or extend
     * existing cooldowns.
     *
     * @param reportsUsed Accepted report count in the current cycle.
     * @return Cooldown duration in milliseconds, or zero when
     *         no new cooldown is triggered.
     */
    public static long getCooldownMillis(int reportsUsed) {

        // The tenth accepted report triggers a full
        // 24-hour reporting suspension.
        if (reportsUsed >= 10) {

            return FULL_SUSPENSION;
        }

        switch (reportsUsed) {

            // Third report: One-minute cooldown.
            case 3:

                return CAUTION_COOLDOWN;

            // Sixth report: Three-minute cooldown.
            case 6:

                return FLAGGED_COOLDOWN;

            // Eighth report: Five-minute cooldown.
            case 8:

                return RESTRICTED_COOLDOWN;

            // Ninth report: Ten-minute cooldown.
            case 9:

                return SUSPENDED_COOLDOWN;

            // All other accepted reports do not
            // trigger a new reporting cooldown.
            default:

                return 0L;
        }
    }


    // ============================================================
    // FULL REPORTING SUSPENSION POLICY
    // ============================================================

    /**
     * Determines whether the full 24-hour reporting suspension
     * threshold has been reached.
     *
     * This method identifies the suspension threshold only.
     * The repository must independently verify whether the
     * suspension remains active using trusted server time.
     *
     * A full reporting suspension does not deactivate the
     * reporter's account or prevent access to notifications
     * and Rescue Beacon functionality.
     *
     * @param reportsUsed Accepted report count in the current cycle.
     * @return True when the full suspension threshold is reached.
     */
    public static boolean isFullySuspended(int reportsUsed) {

        return reportsUsed >= 10;
    }
}