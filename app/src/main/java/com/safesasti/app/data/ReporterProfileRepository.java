package com.safesasti.app.data;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;

import java.util.Arrays;

public final class ReporterProfileRepository {
    private final FirebaseFirestore firestore = FirebaseFirestore.getInstance();

    public Task<DocumentSnapshot> getIdentity(String uid) {
        return firestore.collection("users").document(uid).get();
    }

    public Task<DocumentSnapshot> getCachedReport(String reportId) {
        return firestore.collection("reports").document(reportId).get(Source.CACHE);
    }

    public ListenerRegistration observeReport(String reportId,
                                               EventListener<DocumentSnapshot> listener) {
        return firestore.collection("reports").document(reportId)
                .addSnapshotListener(MetadataChanges.INCLUDE, listener);
    }

    public static final class ReportingActivity {
        public final long totalReports;
        public final long resolved;
        public final Long escalations;

        private ReportingActivity(long totalReports, long resolved, Long escalations) {
            this.totalReports = totalReports;
            this.resolved = resolved;
            this.escalations = escalations;
        }
    }

    public Task<ReportingActivity> getReportingActivity(String uid) {
        return ownedReports(uid).get(Source.SERVER).onSuccessTask(snapshot -> {
            long resolved = 0;
            long escalations = 0;
            boolean escalationCountKnown = true;
            for (DocumentSnapshot report : snapshot) {
                if ("resolved".equals(report.get("status"))) {
                    resolved++;
                }
                Long count = IncidentEscalationRepository.summaryFromReport(report).getCount();
                if (count == null || Long.MAX_VALUE - escalations < count) {
                    escalationCountKnown = false;
                } else {
                    escalations += count;
                }
            }
            return Tasks.forResult(new ReportingActivity(snapshot.size(), resolved,
                    escalationCountKnown ? escalations : null));
        });
    }

    public Task<QuerySnapshot> getLatestReport(String uid) {
        return reportsFor(uid).limit(1).get();
    }

    public ListenerRegistration observeUnresolvedReports(String uid,
                                                          EventListener<QuerySnapshot> listener) {
        return unresolvedReports(uid)
                .addSnapshotListener(MetadataChanges.INCLUDE, listener);
    }

    public Task<QuerySnapshot> getUnresolvedReports(String uid) {
        return unresolvedReports(uid).get(Source.SERVER);
    }

    private Query unresolvedReports(String uid) {
        return reportsFor(uid).whereIn("status", Arrays.asList("pending", "responding"));
    }

    private Query reportsFor(String uid) {
        return ownedReports(uid).orderBy("createdAt", Query.Direction.DESCENDING);
    }

    private Query ownedReports(String uid) {
        return firestore.collection("reports").whereEqualTo("reporterUid", uid);
    }
}
