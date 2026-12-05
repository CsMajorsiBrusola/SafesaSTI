package com.safesasti.app.model;

/**
 * Represents the reporter's current reporting classification
 * under the Reporter Conduct Management System (RCMS).
 *
 * Conduct classifications are used exclusively for operational
 * reporting restriction management and system misuse prevention.
 *
 * Reporting restrictions do not affect authentication,
 * notifications, or Rescue Beacon functionality.
 */
public enum ConductStatus {

    // ============================================================
    // CONDUCT CLASSIFICATIONS
    // ============================================================

    GOOD_STANDING(0, "Good Standing"),
    CAUTIONED(1, "Cautioned"),
    FLAGGED(2, "Flagged"),
    RESTRICTED(3, "Restricted"),
    SUSPENDED(4, "Suspended");


    // ============================================================
    // CLASSIFICATION PROPERTIES
    // ============================================================

    private final int level;
    private final String displayName;


    // ============================================================
    // CONSTRUCTOR
    // ============================================================

    /**
     * Initializes a reporting conduct classification.
     *
     * @param level Numerical restriction level.
     * @param displayName User-readable classification name.
     */
    ConductStatus(int level, String displayName) {

        this.level = level;
        this.displayName = displayName;
    }


    // ============================================================
    // GETTERS
    // ============================================================

    /**
     * Returns the numerical restriction level associated
     * with this conduct classification.
     *
     * @return Restriction level from 0 to 4.
     */
    public int getLevel() {

        return level;
    }

    /**
     * Returns the user-readable name of this conduct
     * classification.
     *
     * @return Conduct classification display name.
     */
    public String getDisplayName() {

        return displayName;
    }


    // ============================================================
    // CONDUCT CLASSIFICATION CONVERSION
    // ============================================================

    /**
     * Retrieves the conduct classification corresponding
     * to the specified numerical restriction level.
     *
     * Invalid restriction levels are rejected rather than
     * silently defaulting to GOOD_STANDING.
     *
     * @param level Numerical restriction level.
     * @return Corresponding conduct classification.
     * @throws IllegalArgumentException If the level is invalid.
     */
    public static ConductStatus fromLevel(int level) {

        for (ConductStatus status : values()) {

            if (status.getLevel() == level) {

                return status;
            }
        }

        throw new IllegalArgumentException(
                "Invalid conduct level: " + level
        );
    }
}