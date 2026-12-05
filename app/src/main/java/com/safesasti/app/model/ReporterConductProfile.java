package com.safesasti.app.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;

import java.util.HashMap;
import java.util.Map;

/**
 * Represents the permanent conduct profile of a registered reporter
 * under the Reporter Conduct Management System (RCMS).
 *
 * Unlike ReportRateLimit, this model maintains accumulated reporting
 * statistics that do not reset when a reporting cooldown or
 * suspension expires.
 *
 * Permanent conduct statistics are updated only when an emergency
 * report has been successfully committed to Firestore.
 *
 * These statistics are intended for operational monitoring,
 * reporting restriction management, and system misuse prevention.
 *
 * Firestore collection:
 * reporterConductProfiles/{uid}
 */
public final class ReporterConductProfile {

    // ============================================================
    // PERMANENT CONDUCT STATISTICS
    // ============================================================

    private final long totalReports;
    private final long totalRestrictions;
    private final long totalSuspensions;

    private final Timestamp lastUpdatedAt;

    private final String lastReportId;


    // ============================================================
    // CONSTRUCTOR
    // ============================================================

    /**
     * Creates a permanent reporter conduct profile.
     *
     * @param totalReports Total successfully accepted reports.
     * @param totalRestrictions Total reporting restriction events.
     * @param totalSuspensions Total full reporting suspensions.
     * @param lastUpdatedAt Timestamp of the latest profile update.
     * @param lastReportId ID of the latest accepted emergency report.
     */
    private ReporterConductProfile(
            long totalReports,
            long totalRestrictions,
            long totalSuspensions,
            Timestamp lastUpdatedAt,
            String lastReportId
    ) {

        this.totalReports = totalReports;
        this.totalRestrictions = totalRestrictions;
        this.totalSuspensions = totalSuspensions;

        this.lastUpdatedAt = lastUpdatedAt;

        this.lastReportId = lastReportId;
    }


    // ============================================================
    // DEFAULT CONDUCT PROFILE
    // ============================================================

    /**
     * Creates an empty conduct profile for a reporter who does not
     * yet have a permanent conduct document in Firestore.
     *
     * This empty profile is used internally and must not be written
     * directly to Firestore.
     *
     * The first accepted emergency report initializes the permanent
     * conduct document with a totalReports value of one.
     *
     * @return Empty reporter conduct profile.
     */
    public static ReporterConductProfile createEmpty() {

        return new ReporterConductProfile(
                0L,
                0L,
                0L,
                null,
                null
        );
    }


    // ============================================================
    // FIRESTORE DOCUMENT CONVERSION
    // ============================================================

    /**
     * Converts a Firestore document into a permanent reporter
     * conduct profile.
     *
     * If the document does not exist, an empty profile is returned.
     *
     * Existing malformed documents are rejected instead of silently
     * resetting permanent conduct statistics.
     *
     * Only the required operational statistics and metadata are
     * retrieved. Additional legacy fields are ignored to maintain
     * compatibility with existing conduct documents during migration.
     *
     * @param document Firestore conduct profile document.
     * @return Converted reporter conduct profile.
     */
    public static ReporterConductProfile fromDocument(
            DocumentSnapshot document
    ) {

        if (document == null) {

            throw new IllegalArgumentException(
                    "Conduct profile document cannot be null."
            );
        }

        if (!document.exists()) {

            return createEmpty();
        }

        // Retrieve and validate the required permanent counters.

        long totalReports =
                requireCounter(document, "totalReports");

        long totalRestrictions =
                requireCounter(document, "totalRestrictions");

        long totalSuspensions =
                requireCounter(document, "totalSuspensions");


        // Retrieve the required profile metadata.

        Timestamp lastUpdatedAt =
                document.getTimestamp("lastUpdatedAt");

        String lastReportId =
                document.getString("lastReportId");


        // Validate accumulated conduct statistics.
        //
        // A stored profile must represent at least one accepted
        // emergency report.
        //
        // Restrictions cannot exceed accepted reports, and full
        // suspensions cannot exceed total restriction events.

        if (totalReports < 1
                || totalRestrictions > totalReports
                || totalSuspensions > totalRestrictions) {

            throw new IllegalStateException(
                    "Invalid permanent conduct statistics."
            );
        }


        // Validate required profile metadata.

        if (lastUpdatedAt == null
                || lastReportId == null
                || lastReportId.isEmpty()
                || lastReportId.length() > 128
                || lastReportId.contains("/")) {

            throw new IllegalStateException(
                    "Incomplete permanent conduct profile."
            );
        }


        return new ReporterConductProfile(
                totalReports,
                totalRestrictions,
                totalSuspensions,
                lastUpdatedAt,
                lastReportId
        );
    }


    // ============================================================
    // CONDUCT PROFILE UPDATE
    // ============================================================

    /**
     * Generates the next permanent conduct profile data for an
     * accepted emergency report.
     *
     * This method does not directly write to Firestore.
     *
     * The returned data must be committed alongside:
     *
     * 1. Emergency report metadata.
     * 2. Emergency voice recording.
     * 3. Temporary reporting restriction state.
     * 4. Permanent reporter conduct profile.
     *
     * All four documents must be written atomically.
     *
     * Permanent counters are incremented only when the complete
     * emergency report transaction succeeds.
     *
     * @param reportsUsed Accepted report count in the current cycle.
     * @param reportId ID of the emergency report being submitted.
     * @return Updated Firestore conduct profile data.
     */
    public Map<String, Object> createNextReportData(
            int reportsUsed,
            String reportId
    ) {

        // Validate the temporary reporting cycle.

        if (reportsUsed < 1 || reportsUsed > 10) {

            throw new IllegalArgumentException(
                    "Invalid reporting cycle count."
            );
        }


        // Validate the emergency report ID.

        if (reportId == null
                || reportId.isEmpty()
                || reportId.length() > 128
                || reportId.contains("/")) {

            throw new IllegalArgumentException(
                    "Invalid emergency report ID."
            );
        }


        // Prevent reuse of the latest accepted report.
        //
        // Firestore Security Rules provide additional protection
        // against unauthorized or duplicate report submissions.

        if (reportId.equals(lastReportId)) {

            throw new IllegalStateException(
                    "Emergency report has already been recorded."
            );
        }


        // Determine whether the current report triggers
        // a new reporting restriction.

        boolean restrictionEvent =
                isRestrictionEvent(reportsUsed);


        // The tenth accepted report triggers a full
        // 24-hour reporting suspension.

        boolean suspensionEvent =
                reportsUsed == 10;


        // ========================================================
        // PERMANENT COUNTER CALCULATION
        // ========================================================

        // Increment the lifetime report count.
        //
        // Every successfully accepted emergency report contributes
        // to this counter regardless of the current restriction level.

        long nextTotalReports =
                totalReports + 1L;


        // Increment permanent restriction statistics only when
        // the accepted report triggers a new cooldown or suspension.

        long nextTotalRestrictions =
                totalRestrictions
                        + (restrictionEvent ? 1L : 0L);


        // Increment permanent suspension statistics only when
        // the accepted report triggers the full 24-hour suspension.

        long nextTotalSuspensions =
                totalSuspensions
                        + (suspensionEvent ? 1L : 0L);


        // ========================================================
        // FIRESTORE DATA CONSTRUCTION
        // ========================================================

        Map<String, Object> data = new HashMap<>();


        // Store the accumulated number of accepted reports.

        data.put(
                "totalReports",
                nextTotalReports
        );


        // Store the accumulated number of restriction events.

        data.put(
                "totalRestrictions",
                nextTotalRestrictions
        );


        // Store the accumulated number of full reporting suspensions.

        data.put(
                "totalSuspensions",
                nextTotalSuspensions
        );


        // Require an authoritative server-generated timestamp.
        //
        // This prevents the device's local clock from determining
        // when the permanent conduct profile was updated.

        data.put(
                "lastUpdatedAt",
                FieldValue.serverTimestamp()
        );


        // Associate this conduct update with the corresponding
        // successfully accepted emergency report.

        data.put(
                "lastReportId",
                reportId
        );


        return data;
    }


    // ============================================================
    // CONDUCT POLICY HELPERS
    // ============================================================

    /**
     * Determines whether the accepted report triggers
     * a new reporting restriction.
     *
     * Restriction thresholds:
     *
     * Report 3  - 1-minute cooldown.
     * Report 6  - 3-minute cooldown.
     * Report 8  - 5-minute cooldown.
     * Report 9  - 10-minute cooldown.
     * Report 10 - 24-hour reporting suspension.
     *
     * A full reporting suspension is also counted as a
     * restriction event.
     *
     * @param reportsUsed Accepted report count in the current cycle.
     * @return True when a reporting restriction is triggered.
     */
    public static boolean isRestrictionEvent(
            int reportsUsed
    ) {

        switch (reportsUsed) {

            case 3:
            case 6:
            case 8:
            case 9:
            case 10:

                return true;

            default:

                return false;
        }
    }

    /**
     * Determines whether the reporter has previously received
     * a reporting restriction.
     *
     * This does not indicate whether a restriction is
     * currently active.
     *
     * @return True when a restriction has previously occurred.
     */
    public boolean hasRestrictionHistory() {

        return totalRestrictions > 0L;
    }

    /**
     * Determines whether the reporter has previously received
     * a full reporting suspension.
     *
     * This does not indicate whether the suspension is
     * currently active.
     *
     * @return True when a suspension has previously occurred.
     */
    public boolean hasSuspensionHistory() {

        return totalSuspensions > 0L;
    }


    // ============================================================
    // DOCUMENT VALIDATION HELPERS
    // ============================================================

    /**
     * Retrieves and validates a required non-negative
     * integer counter from a Firestore document.
     *
     * Missing or invalid counters must not be replaced
     * with zero because doing so could erase accumulated
     * permanent conduct statistics.
     *
     * @param document Firestore conduct profile document.
     * @param field Required counter field.
     * @return Validated counter value.
     */
    private static long requireCounter(
            DocumentSnapshot document,
            String field
    ) {

        Object value = document.get(field);

        if (!(value instanceof Long)
                && !(value instanceof Integer)) {

            throw new IllegalStateException(
                    "Missing or invalid conduct counter: "
                            + field
            );
        }

        long counter = ((Number) value).longValue();

        if (counter < 0L) {

            throw new IllegalStateException(
                    "Negative conduct counter: "
                            + field
            );
        }

        return counter;
    }


    // ============================================================
    // GETTERS
    // ============================================================

    /**
     * Returns the lifetime number of accepted emergency reports.
     *
     * @return Total accepted emergency reports.
     */
    public long getTotalReports() {

        return totalReports;
    }

    /**
     * Returns the lifetime number of reporting restriction events.
     *
     * @return Total reporting restrictions.
     */
    public long getTotalRestrictions() {

        return totalRestrictions;
    }

    /**
     * Returns the lifetime number of full reporting suspensions.
     *
     * @return Total full reporting suspensions.
     */
    public long getTotalSuspensions() {

        return totalSuspensions;
    }

    /**
     * Returns the server-generated timestamp of the latest
     * permanent conduct profile update.
     *
     * @return Latest profile update timestamp.
     */
    public Timestamp getLastUpdatedAt() {

        return lastUpdatedAt;
    }

    /**
     * Returns the ID of the latest accepted emergency report
     * associated with the permanent conduct profile.
     *
     * @return Latest accepted emergency report ID.
     */
    public String getLastReportId() {

        return lastReportId;
    }
}