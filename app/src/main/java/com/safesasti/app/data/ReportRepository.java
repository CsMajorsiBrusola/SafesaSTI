package com.safesasti.app.data;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.Source;

import com.safesasti.app.model.EmergencyReport;
import com.safesasti.app.model.SOSMode;

public class ReportRepository {

    private final FirebaseAuth firebaseAuth;
    private final FirebaseFirestore firestore;

    public interface ReportCallback {

        void onSuccess(String reportId);

        void onFailure(String message);
    }

    public ReportRepository() {

        firebaseAuth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();
    }

    // Generate a unique ID for each emergency report
    public String generateReportId() {

        return firestore.collection("reports")
                .document()
                .getId();
    }

    public void submitReport(
            String reportId,
            SOSMode emergencyType,
            ReportCallback callback) {

        // Validate emergency category
        if (emergencyType == null) {

            callback.onFailure(
                    "Invalid emergency category."
            );

            return;
        }

        // Validate report ID
        if (reportId == null || reportId.trim().isEmpty()) {

            callback.onFailure(
                    "Invalid report identification."
            );

            return;
        }

        // Retrieve authenticated Firebase user
        FirebaseUser currentUser =
                firebaseAuth.getCurrentUser();

        if (currentUser == null) {

            callback.onFailure(
                    "Your account could not be authenticated."
            );

            return;
        }

        String uid = currentUser.getUid();

        // Retrieve verified user profile from Firestore
        firestore.collection("users")
                .document(uid)
                .get(Source.SERVER)
                .addOnSuccessListener(document -> {

                    if (!document.exists()) {

                        callback.onFailure(
                                "Your user profile could not be found."
                        );

                        return;
                    }

                    String identificationNumber =
                            document.getString("identificationNumber");

                    String fullName =
                            document.getString("fullName");

                    String role =
                            document.getString("role");

                    String accountStatus =
                            document.getString("accountStatus");

                    // Validate account status
                    if (!"active".equals(accountStatus)) {

                        callback.onFailure(
                                "Your account is currently unavailable."
                        );

                        return;
                    }

                    // Validate required profile information
                    if (isEmpty(identificationNumber)
                            || isEmpty(fullName)
                            || isEmpty(role)) {

                        callback.onFailure(
                                "Your user profile is incomplete."
                        );

                        return;
                    }

                    // Construct emergency report
                    EmergencyReport report =
                            new EmergencyReport(
                                    uid,
                                    identificationNumber,
                                    fullName,
                                    role,
                                    emergencyType
                            );

                    // Submit report to Firestore
                    saveReport(reportId, report, callback);

                })
                .addOnFailureListener(e -> callback.onFailure(
                        "Unable to retrieve your user profile. "
                                + "Please check your connection or account access."
                ));
    }

    private void saveReport(
            String reportId,
            EmergencyReport report,
            ReportCallback callback) {

        DocumentReference reportReference =
                firestore.collection("reports")
                        .document(reportId);

        reportReference.set(report.toMap())
                .addOnSuccessListener(unused -> callback.onSuccess(reportId))
                .addOnFailureListener(e -> callback.onFailure(
                        "Unable to submit your emergency report."
                ));
    }

    private boolean isEmpty(String value) {

        return value == null || value.trim().isEmpty();
    }
}