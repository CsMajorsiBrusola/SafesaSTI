package com.safesasti.app.model;

import com.google.firebase.Timestamp;

/** Estimates escalation waits from Firestore timestamps and locally trusted server time. */
public final class EscalationCooldown {
    public static final long UNKNOWN_MILLIS = -1L;

    private static final long CRITICAL_INTERVAL_MILLIS = 15_000L;
    private static final long[] REGULAR_INTERVALS_MILLIS = {30_000L, 60_000L, 120_000L,
            180_000L, 300_000L};

    private EscalationCooldown() {}

    /** Returns the estimated wait, zero if no hold applies, or UNKNOWN_MILLIS. */
    public static long remainingMillis(EscalationSummary summary, EscalationPriority priority,
                                       long trustedNowMillis) {
        Long count = summary.getCount();
        if (count == null) {
            return UNKNOWN_MILLIS;
        }

        Timestamp last;
        long interval;
        if (priority == EscalationPriority.CRITICAL) {
            if (!summary.hasValidCriticalTimestamp()) {
                return UNKNOWN_MILLIS;
            }
            last = summary.getLastCriticalAt();
            if (last == null) {
                return 0;
            }
            interval = CRITICAL_INTERVAL_MILLIS;
        } else {
            if (count == 0) {
                return 0;
            }
            last = summary.getLastEscalatedAt();
            if (last == null) {
                return UNKNOWN_MILLIS;
            }
            int step = (int) Math.min(count - 1, REGULAR_INTERVALS_MILLIS.length - 1);
            interval = REGULAR_INTERVALS_MILLIS[step];
        }

        return trustedNowMillis > 0
                ? Math.max(0, last.toDate().getTime() + interval - trustedNowMillis)
                : UNKNOWN_MILLIS;
    }
}
