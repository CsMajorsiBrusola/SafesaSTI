package com.safesasti.app.model;

import androidx.annotation.Nullable;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;

/** Read-only representation of one permanent escalation history entry. */
public final class IncidentEscalation {
    private final String reportId;
    private final String requestId;
    private final String reporterUid;
    private final EscalationReason reason;
    private final long sequence;
    private final Timestamp createdAt;
    private final boolean hasAudio;
    private final Timestamp acknowledgedAt;
    private final String acknowledgedBy;

    private IncidentEscalation(String reportId, String requestId, String reporterUid,
                               EscalationReason reason, long sequence, Timestamp createdAt,
                               boolean hasAudio, @Nullable Timestamp acknowledgedAt,
                               @Nullable String acknowledgedBy) {
        this.reportId = reportId;
        this.requestId = requestId;
        this.reporterUid = reporterUid;
        this.reason = reason;
        this.sequence = sequence;
        this.createdAt = createdAt;
        this.hasAudio = hasAudio;
        this.acknowledgedAt = acknowledgedAt;
        this.acknowledgedBy = acknowledgedBy;
    }

    public static IncidentEscalation fromDocument(String reportId, DocumentSnapshot document) {
        Object reasonCode = document.get("reason");
        Object sequence = document.get("sequence");
        Object createdAt = document.get("createdAt");
        Object hasAudio = document.get("hasAudio");
        Object acknowledgedAt = document.get("acknowledgedAt");
        Object acknowledgedBy = document.get("acknowledgedBy");
        Object reporterUid = document.get("reporterUid");
        if (!(reasonCode instanceof String) || !(sequence instanceof Long) || (Long) sequence < 1
                || !(createdAt instanceof Timestamp) || !(hasAudio instanceof Boolean)
                || !(reporterUid instanceof String) || ((String) reporterUid).isEmpty()
                || (acknowledgedAt != null && !(acknowledgedAt instanceof Timestamp))
                || (acknowledgedBy != null && (!(acknowledgedBy instanceof String)
                || ((String) acknowledgedBy).isEmpty()))
                || ((acknowledgedAt == null) != (acknowledgedBy == null))) {
            throw new IllegalArgumentException("Invalid escalation history entry");
        }

        EscalationReason reason = EscalationReason.valueOf((String) reasonCode);
        if (!reason.getPriority().name().equals(document.get("priority"))) {
            throw new IllegalArgumentException("Escalation priority does not match its reason");
        }

        return new IncidentEscalation(reportId, document.getId(), (String) reporterUid, reason,
                (Long) sequence, (Timestamp) createdAt, (Boolean) hasAudio,
                (Timestamp) acknowledgedAt, (String) acknowledgedBy);
    }

    public String getReportId() {
        return reportId;
    }

    public String getRequestId() {
        return requestId;
    }

    public String getReporterUid() {
        return reporterUid;
    }

    public EscalationReason getReason() {
        return reason;
    }

    public EscalationPriority getPriority() {
        return reason.getPriority();
    }

    public long getSequence() {
        return sequence;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public boolean hasAudio() {
        return hasAudio;
    }

    /** The recording remains a separate document and is not fetched by history reads. */
    @Nullable
    public String getAudioPath() {
        return hasAudio ? "reports/" + reportId + "/escalations/" + requestId + "/audio/recording"
                : null;
    }

    @Nullable
    public Timestamp getAcknowledgedAt() {
        return acknowledgedAt;
    }

    @Nullable
    public String getAcknowledgedBy() {
        return acknowledgedBy;
    }
}
