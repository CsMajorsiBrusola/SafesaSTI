package com.safesasti.app.data;

import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.safesasti.app.BuildConfig;
import com.safesasti.app.model.EscalationCooldown;
import com.safesasti.app.model.EscalationPriority;
import com.safesasti.app.model.EscalationReason;
import com.safesasti.app.model.EscalationSummary;
import com.safesasti.app.model.IncidentEscalation;
import com.safesasti.app.model.ReportAudio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Handles incident escalation reads and atomic submission. */
public final class IncidentEscalationRepository {
    private static final int MAX_PAGE_SIZE = 50;

    private final ReportRateLimitRepository trustedTime;

    public IncidentEscalationRepository(ReportRateLimitRepository trustedTime) {
        this.trustedTime = trustedTime;
    }

    public static EscalationSummary summaryFromReport(DocumentSnapshot report) {
        return EscalationSummary.fromField(report.get("escalationSummary"));
    }

    public long getEstimatedCooldownMillis(EscalationSummary summary, EscalationPriority priority) {
        return EscalationCooldown.remainingMillis(summary, priority,
                trustedTime.getTrustedCurrentTimeMillis());
    }

    public static boolean isSubmissionEnabled() {
        if (!BuildConfig.DEBUG) {
            return false;
        }
        String projectId = FirebaseApp.getInstance().getOptions().getProjectId();
        return (BuildConfig.ESCALATION_EMULATOR
                    && "demo-safesasti-escalation".equals(projectId))
                || (BuildConfig.ESCALATION_LIVE_TEST
                    && "safesasti".equals(projectId));
    }

    /**
     * Allocates a request ID without a network call and prepares any audio once.
     * Keep the returned request and reuse it for every retry of this submission.
     */
    public PreparedSubmission prepareSubmission(DocumentSnapshot report, EscalationReason reason,
                                                 @Nullable byte[] audioBytes)
            throws FirebaseFirestoreException {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            throw unauthenticated();
        }
        String uid = user.getUid();
        if (!isOwnedReport(report, uid)) {
            throw accessDenied();
        }
        if (reason == null) {
            throw new IllegalArgumentException("Escalation reason required");
        }

        Map<String, Object> audio = null;
        if (audioBytes != null) {
            audio = new ReportAudio(uid, audioBytes).toMap();
            // Escalation audio is scoped by its parent report and history entry.
            audio.remove("reporterUid");
        }
        DocumentReference request = report.getReference().collection("escalations").document();
        return new PreparedSubmission(report.getReference(), request, uid, reason, audio);
    }

    /**
     * Returns the request ID after commit, including when the same request already succeeded.
     * Firestore rules must enforce the authoritative eligibility and cooldown checks.
     */
    public Task<String> submitEscalation(PreparedSubmission submission) {
        if (!isSubmissionEnabled()
                || submission.report.getFirestore() != FirebaseFirestore.getInstance()) {
            return Tasks.forException(precondition("ESCALATION_SUBMISSION_DISABLED"));
        }
        if (!isCurrentUser(submission.reporterUid)) {
            return Tasks.forException(unauthenticated());
        }
        DocumentReference account = submission.report.getFirestore().collection("users")
                .document(submission.reporterUid);
        return submission.report.getFirestore().runTransaction(transaction -> {
            if (!isCurrentUser(submission.reporterUid)) {
                throw unauthenticated();
            }
            DocumentSnapshot report = transaction.get(submission.report);
            if (!isOwnedReport(report, submission.reporterUid)) {
                throw accessDenied();
            }
            DocumentSnapshot existing = transaction.get(submission.request);
            DocumentSnapshot user = transaction.get(account);

            if (!isCurrentUser(submission.reporterUid)) {
                throw unauthenticated();
            }
            if (!user.exists() || !"active".equals(user.get("accountStatus"))) {
                throw accessDenied();
            }

            EscalationPriority priority = submission.reason.getPriority();
            if (existing.exists()) {
                if (!submission.reporterUid.equals(existing.get("reporterUid"))) {
                    throw accessDenied();
                }
                if (!submission.reason.name().equals(existing.get("reason"))
                        || !priority.name().equals(existing.get("priority"))
                        || !Boolean.valueOf(submission.audio != null).equals(existing.get("hasAudio"))) {
                    throw new FirebaseFirestoreException("Escalation request ID already used",
                            FirebaseFirestoreException.Code.ALREADY_EXISTS);
                }
                return submission.getRequestId();
            }

            Object status = report.get("status");
            if (!"pending".equals(status) && !"responding".equals(status)) {
                throw precondition("INCIDENT_NOT_OPEN");
            }
            EscalationSummary summary = summaryFromReport(report);
            if ((summary.isLegacy() && report.contains("escalationSummary"))
                    || !summary.isValidForSubmission()) {
                throw precondition("ESCALATION_SUMMARY_INVALID");
            }
            // A missing local time estimate delegates eligibility to the server rules.
            if (getEstimatedCooldownMillis(summary, priority) > 0) {
                throw precondition("ESCALATION_COOLDOWN_ACTIVE");
            }

            long nextCount = summary.getCount() + 1;
            long nextUnacknowledged = summary.getUnacknowledgedCount() + 1;
            FieldValue serverTime = FieldValue.serverTimestamp();
            Map<String, Object> entry = new HashMap<>();
            entry.put("reporterUid", submission.reporterUid);
            entry.put("reason", submission.reason.name());
            entry.put("priority", priority.name());
            entry.put("sequence", nextCount);
            entry.put("createdAt", serverTime);
            entry.put("hasAudio", submission.audio != null);

            Map<String, Object> updates = new HashMap<>();
            updates.put("escalationSummary.count", nextCount);
            updates.put("escalationSummary.unacknowledgedCount", nextUnacknowledged);
            updates.put("escalationSummary.lastEscalationId", submission.getRequestId());
            updates.put("escalationSummary.lastPriority", priority.name());
            updates.put("escalationSummary.lastEscalatedAt", serverTime);
            if (priority == EscalationPriority.CRITICAL) {
                updates.put("escalationSummary.lastCriticalAt", serverTime);
            }

            transaction.set(submission.request, entry);
            transaction.update(submission.report, updates);
            if (submission.audio != null) {
                transaction.set(submission.request.collection("audio").document("recording"),
                        submission.audio);
            }
            return submission.getRequestId();
        });
    }

    /**
     * Reads one history page for a report already loaded by the caller.
     * Firestore rules must independently enforce ownership on the parent report.
     */
    public Task<HistoryPage> getHistoryPage(DocumentSnapshot report,
                                            @Nullable DocumentSnapshot after, int pageSize) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            return Tasks.forException(unauthenticated());
        }
        String uid = user.getUid();
        if (!isOwnedReport(report, uid)) {
            return Tasks.forException(accessDenied());
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            return Tasks.forException(new IllegalArgumentException("Invalid history page size"));
        }

        CollectionReference history = report.getReference().collection("escalations");
        if (after != null && !history.equals(after.getReference().getParent())) {
            return Tasks.forException(new IllegalArgumentException("Invalid history cursor"));
        }
        Query query = history.orderBy("createdAt", Query.Direction.DESCENDING).limit(pageSize);
        if (after != null) {
            query = query.startAfter(after);
        }

        return query.get().continueWith(task -> {
            if (!isCurrentUser(uid)) {
                throw accessDenied();
            }
            QuerySnapshot snapshot = task.getResult(FirebaseFirestoreException.class);
            List<DocumentSnapshot> documents = snapshot.getDocuments();
            List<IncidentEscalation> entries = new ArrayList<>(documents.size());
            for (DocumentSnapshot document : documents) {
                if (!uid.equals(document.get("reporterUid"))) {
                    throw accessDenied();
                }
                entries.add(IncidentEscalation.fromDocument(report.getId(), document));
            }
            DocumentSnapshot next = documents.size() == pageSize
                    ? documents.get(documents.size() - 1) : null;
            return new HistoryPage(entries, next, snapshot.getMetadata().isFromCache());
        });
    }

    private static boolean isOwnedReport(DocumentSnapshot report, String uid) {
        return report.exists() && "reports".equals(report.getReference().getParent().getPath())
                && uid.equals(report.get("reporterUid"));
    }

    private static boolean isCurrentUser(String uid) {
        FirebaseUser current = FirebaseAuth.getInstance().getCurrentUser();
        return current != null && uid.equals(current.getUid());
    }

    private static FirebaseFirestoreException unauthenticated() {
        return new FirebaseFirestoreException("Authentication required",
                FirebaseFirestoreException.Code.UNAUTHENTICATED);
    }

    private static FirebaseFirestoreException accessDenied() {
        return new FirebaseFirestoreException("Incident escalation is unavailable for this account",
                FirebaseFirestoreException.Code.PERMISSION_DENIED);
    }

    private static FirebaseFirestoreException precondition(String message) {
        return new FirebaseFirestoreException(message,
                FirebaseFirestoreException.Code.FAILED_PRECONDITION);
    }

    public static final class PreparedSubmission {
        private final DocumentReference report;
        private final DocumentReference request;
        private final String reporterUid;
        private final EscalationReason reason;
        private final Map<String, Object> audio;

        private PreparedSubmission(DocumentReference report, DocumentReference request,
                                   String reporterUid, EscalationReason reason,
                                   @Nullable Map<String, Object> audio) {
            this.report = report;
            this.request = request;
            this.reporterUid = reporterUid;
            this.reason = reason;
            this.audio = audio == null ? null : Collections.unmodifiableMap(audio);
        }

        public String getRequestId() {
            return request.getId();
        }
    }

    public static final class HistoryPage {
        private final List<IncidentEscalation> entries;
        private final DocumentSnapshot nextCursor;
        private final boolean fromCache;

        private HistoryPage(List<IncidentEscalation> entries,
                            @Nullable DocumentSnapshot nextCursor, boolean fromCache) {
            this.entries = Collections.unmodifiableList(entries);
            this.nextCursor = nextCursor;
            this.fromCache = fromCache;
        }

        public List<IncidentEscalation> getEntries() {
            return entries;
        }

        @Nullable
        public DocumentSnapshot getNextCursor() {
            return nextCursor;
        }

        public boolean isFromCache() {
            return fromCache;
        }
    }
}
