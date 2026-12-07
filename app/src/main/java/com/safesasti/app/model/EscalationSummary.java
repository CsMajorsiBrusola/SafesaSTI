package com.safesasti.app.model;

import androidx.annotation.Nullable;

import com.google.firebase.Timestamp;

import java.util.Map;

/** Escalation counters and cooldown timestamps carried by an incident snapshot. */
public final class EscalationSummary {
    private final boolean legacy;
    private final Long count;
    private final Long unacknowledgedCount;
    private final Timestamp lastEscalatedAt;
    private final Timestamp lastCriticalAt;
    private final boolean validCriticalTimestamp;
    private final String lastEscalationId;
    private final EscalationPriority lastPriority;
    private final String lastAcknowledgedEscalationId;
    private final boolean validForSubmission;

    private EscalationSummary(boolean legacy, Long count, Long unacknowledgedCount,
                              Map<?, ?> fields) {
        this.legacy = legacy;
        this.count = count;
        this.unacknowledgedCount = unacknowledgedCount;

        Object lastEscalated = fields.get("lastEscalatedAt");
        Object lastCritical = fields.get("lastCriticalAt");
        lastEscalatedAt = lastEscalated instanceof Timestamp ? (Timestamp) lastEscalated : null;
        lastCriticalAt = lastCritical instanceof Timestamp ? (Timestamp) lastCritical : null;
        validCriticalTimestamp = lastCritical == null || lastCritical instanceof Timestamp;
        lastEscalationId = string(fields.get("lastEscalationId"));
        lastPriority = priority(fields.get("lastPriority"));
        lastAcknowledgedEscalationId = string(fields.get("lastAcknowledgedEscalationId"));
        validForSubmission = count != null && count < Long.MAX_VALUE
                && unacknowledgedCount != null
                && (!fields.containsKey("lastCriticalAt") || lastCriticalAt != null)
                && (!fields.containsKey("lastAcknowledgedEscalationId")
                    || isNonempty(lastAcknowledgedEscalationId))
                && (count == 0
                    ? !fields.containsKey("lastEscalatedAt") && lastCriticalAt == null
                    : lastEscalatedAt != null && isNonempty(lastEscalationId) && lastPriority != null);
    }

    /** Missing summaries are legacy zero-count reports. Malformed counts are unknown. */
    public static EscalationSummary fromField(@Nullable Object value) {
        if (value == null) {
            return new EscalationSummary(true, 0L, 0L, java.util.Collections.emptyMap());
        }
        if (!(value instanceof Map)) {
            return new EscalationSummary(false, null, null, java.util.Collections.emptyMap());
        }
        Map<?, ?> fields = (Map<?, ?>) value;
        Long count = nonnegativeLong(fields.get("count"));
        Long unacknowledged = nonnegativeLong(fields.get("unacknowledgedCount"));
        if (count == null || (unacknowledged != null && unacknowledged > count)) {
            unacknowledged = null;
        }
        return new EscalationSummary(false, count, unacknowledged, fields);
    }

    public boolean isLegacy() {
        return legacy;
    }

    public boolean isValidForSubmission() {
        return validForSubmission;
    }

    @Nullable
    public Long getCount() {
        return count;
    }

    @Nullable
    public Long getUnacknowledgedCount() {
        return unacknowledgedCount;
    }

    @Nullable
    public Timestamp getLastEscalatedAt() {
        return lastEscalatedAt;
    }

    @Nullable
    public Timestamp getLastCriticalAt() {
        return lastCriticalAt;
    }

    boolean hasValidCriticalTimestamp() {
        return validCriticalTimestamp;
    }

    @Nullable
    public String getLastEscalationId() {
        return lastEscalationId;
    }

    @Nullable
    public EscalationPriority getLastPriority() {
        return lastPriority;
    }

    @Nullable
    public String getLastAcknowledgedEscalationId() {
        return lastAcknowledgedEscalationId;
    }

    private static Long nonnegativeLong(Object value) {
        return value instanceof Long && (Long) value >= 0 ? (Long) value : null;
    }

    private static String string(Object value) {
        return value instanceof String ? (String) value : null;
    }

    private static boolean isNonempty(@Nullable String value) {
        return value != null && !value.isEmpty();
    }

    private static EscalationPriority priority(Object value) {
        if (!(value instanceof String)) {
            return null;
        }
        try {
            return EscalationPriority.valueOf((String) value);
        } catch (IllegalArgumentException unknownPriority) {
            return null;
        }
    }
}
