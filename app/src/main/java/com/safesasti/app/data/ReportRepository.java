package com.safesasti.app.data;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.WriteBatch;
import com.google.firebase.installations.FirebaseInstallations;

import com.safesasti.app.model.EmergencyReport;
import com.safesasti.app.model.ReportAudio;
import com.safesasti.app.model.SOSMode;
import com.safesasti.app.messaging.AcknowledgmentService;

import java.io.File;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Manages emergency report submissions to Firebase Firestore.
 *
 * Responsible for validating report information, retrieving verified
 * user profiles, preparing audio recordings, and saving report
 * metadata and audio through an atomic batch operation.
 */
public class ReportRepository {

    private static final String TAG = "ReportRepository";

    private final FirebaseAuth firebaseAuth;
    private final FirebaseFirestore firestore;

    // Allows background operations to return execution to the UI thread.
    private final Handler mainHandler =
            new Handler(Looper.getMainLooper());

    /**
     * Communicates submission results to the calling activity.
     */
    public interface ReportCallback {

        /**
         * Called when Firestore successfully commits the report and audio.
         *
         * @param reportId Unique identifier of the submitted report.
         */
        void onSuccess(String reportId);

        /**
         * Called when validation or submission fails.
         *
         * @param message Error message to display to the reporter.
         */
        void onFailure(String message);
    }

    /**
     * Initializes the Firebase Authentication and Firestore instances
     * used for report submissions.
     */
    public ReportRepository() {

        firebaseAuth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();
    }

    /**
     * Generates a unique Firestore document ID without creating
     * a document in the database.
     *
     * The same ID is used for the report and its audio document
     * and is retained during submission retries.
     *
     * @return Unique report identifier.
     */
    public String generateReportId() {

        return firestore.collection("reports")
                .document()
                .getId();
    }

    /**
     * Validates an emergency report and retrieves the authenticated
     * reporter's verified profile before preparing the audio recording.
     *
     * @param reportId Unique identifier assigned to the report.
     * @param emergencyType Selected emergency category.
     * @param audioFile Local file containing the voice recording.
     * @param callback Receives the submission result.
     */
    public void submitReport(
            String reportId,
            SOSMode emergencyType,
            File audioFile,
            ReportCallback callback) {

        // Ensure an emergency category has been selected.
        if (emergencyType == null) {

            callback.onFailure("Invalid emergency category.");
            return;
        }

        // Reject missing IDs and IDs containing document path separators.
        if (reportId == null
                || reportId.trim().isEmpty()
                || reportId.contains("/")) {

            callback.onFailure("Invalid report identification.");
            return;
        }

        // Ensure the recording exists and contains data.
        if (audioFile == null
                || !audioFile.isFile()
                || audioFile.length() <= 0) {

            callback.onFailure("Invalid voice recording.");
            return;
        }

        // Reject recordings exceeding the application's audio size limit.
        if (audioFile.length() > ReportAudio.MAX_AUDIO_SIZE_BYTES) {

            callback.onFailure(
                    "Voice recording exceeds the maximum file size."
            );

            return;
        }

        // Retrieve the currently authenticated Firebase user.
        FirebaseUser currentUser =
                firebaseAuth.getCurrentUser();

        if (currentUser == null) {

            callback.onFailure(
                    "Your account could not be authenticated."
            );

            return;
        }

        String uid = currentUser.getUid();

        // Retrieve the latest verified profile directly from Firestore
        // instead of relying on potentially outdated cached information.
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

                    // Only active accounts may submit emergency reports.
                    if (!"active".equals(accountStatus)) {

                        callback.onFailure(
                                "Your account is currently unavailable."
                        );

                        return;
                    }

                    // Ensure all required reporter information is present.
                    if (isEmpty(identificationNumber)
                            || isEmpty(fullName)
                            || isEmpty(role)) {

                        callback.onFailure(
                                "Your user profile is incomplete."
                        );

                        return;
                    }

                    // Construct report metadata using verified profile
                    // information rather than manually entered details.
                    EmergencyReport report =
                            new EmergencyReport(
                                    uid,
                                    identificationNumber,
                                    fullName,
                                    role,
                                    emergencyType,
                                    reportId
                            );

                    // Prepare the recording without blocking the UI thread.
                    prepareAudio(
                            reportId,
                            uid,
                            report,
                            audioFile,
                            callback
                    );

                })
                .addOnFailureListener(e -> {

                    Log.e(TAG, "Profile retrieval failed", e);

                    callback.onFailure(
                            "Unable to retrieve your user profile. "
                                    + "Please check your connection or account access."
                    );
                });
    }

    /**
     * Reads the recorded audio on a background thread and constructs
     * a ReportAudio object for Firestore storage.
     *
     * Returns execution to the main thread before initiating the
     * database submission or reporting an error.
     *
     * @param reportId Unique identifier of the emergency report.
     * @param uid Firebase UID of the authenticated reporter.
     * @param report Prepared emergency report metadata.
     * @param audioFile Local voice recording file.
     * @param callback Receives the submission result.
     */
    private void prepareAudio(
            String reportId,
            String uid,
            EmergencyReport report,
            File audioFile,
            ReportCallback callback) {

        new Thread(() -> {

            try {

                // Read the existing audio file as binary data.
                byte[] audioBytes = readAudioBytes(audioFile);

                // Prepare the binary data and associated audio metadata.
                ReportAudio reportAudio =
                        new ReportAudio(uid, audioBytes);

                mainHandler.post(() -> {

                    FirebaseUser currentUser =
                            firebaseAuth.getCurrentUser();

                    // Revalidate the authentication session in case
                    // the account changed during audio preparation.
                    if (currentUser == null
                            || !uid.equals(currentUser.getUid())) {

                        callback.onFailure(
                                "Your authentication session has changed."
                        );

                        return;
                    }

                    // Submit the prepared report and audio together.
                    saveReport(
                            reportId,
                            report,
                            reportAudio,
                            callback
                    );
                });

            } catch (IOException | IllegalArgumentException e) {

                Log.e(TAG, "Audio preparation failed", e);

                // Deliver the error callback on the main thread.
                mainHandler.post(() ->
                        callback.onFailure(
                                "Unable to prepare your voice recording."
                        )
                );
            }

        }, "ReportAudioWorker").start();
    }

    /**
     * Reads the recorded audio file into a byte array while enforcing
     * the maximum permitted audio size.
     *
     * Uses buffered reading and try-with-resources to ensure that
     * file streams are closed automatically.
     *
     * This method preserves the original audio encoding and does
     * not perform audio format conversion.
     *
     * @param audioFile Local voice recording file.
     * @return Byte array containing the original audio data.
     * @throws IOException If reading fails or the size limit is exceeded.
     */
    private byte[] readAudioBytes(File audioFile)
            throws IOException {

        try (
                FileInputStream input =
                        new FileInputStream(audioFile);

                ByteArrayOutputStream output =
                        new ByteArrayOutputStream()
        ) {

            byte[] buffer = new byte[4096];

            int bytesRead;
            int totalBytes = 0;

            // Read the file in chunks instead of loading it all at once.
            while ((bytesRead = input.read(buffer)) != -1) {

                totalBytes += bytesRead;

                // Recheck the size limit while reading to prevent
                // oversized recordings from being loaded into memory.
                if (totalBytes > ReportAudio.MAX_AUDIO_SIZE_BYTES) {

                    throw new IOException(
                            "Audio exceeds maximum file size."
                    );
                }

                output.write(buffer, 0, bytesRead);
            }

            return output.toByteArray();
        }
    }

    /**
     * Retrieves the Firebase Installation ID before saving
     * the emergency report and its associated audio.
     *
     * Notification registration failures must not prevent
     * emergency report submission.
     */
    private void saveReport(
            String reportId,
            EmergencyReport report,
            ReportAudio reportAudio,
            ReportCallback callback
    ) {

        // Retrieve the installation ID without blocking submission.
        FirebaseInstallations.getInstance()
                .getId()
                .addOnCompleteListener(task -> {

                    String installationId = null;

                    if (task.isSuccessful()) {
                        installationId = task.getResult();
                    } else {
                        Log.w(TAG,
                                "Unable to retrieve FCM Installation ID",
                                task.getException());
                    }

                    commitReport(
                            reportId,
                            report,
                            reportAudio,
                            installationId,
                            callback
                    );
                });
    }

    /**
     * Saves emergency report metadata, notification routing
     * information, and audio using an atomic batch operation.
     *
     * Both documents share the same report ID.
     * Either both documents are committed or neither is committed.
     */
    private void commitReport(
            String reportId,
            EmergencyReport report,
            ReportAudio reportAudio,
            String installationId,
            ReportCallback callback
    ) {

        // Reference the emergency report document.
        DocumentReference reportReference =
                firestore.collection("reports").document(reportId);

        // Reference the corresponding audio document.
        DocumentReference audioReference =
                firestore.collection("reportAudio").document(reportId);

        // Prepare a mutable copy of the report metadata.
        Map<String, Object> reportData =
                new HashMap<>(report.toMap());

        // Include notification routing information when available.
        if (!isEmpty(installationId)) {
           reportData.put("fcmInstallationId", installationId);
        }

        // Group both writes into a single atomic operation.
        WriteBatch batch = firestore.batch();

        batch.set(reportReference, reportData);
        batch.set(audioReference, reportAudio.toMap());

        // Commit both documents and wait for server confirmation.
        batch.commit()
                .addOnSuccessListener(unused -> {

                    // Confirm successful emergency report submission.
                    callback.onSuccess(reportId);

                    // Independently request automatic acknowledgment.
                    // Notification failures must not affect submission.
                    if (!isEmpty(installationId)) {

                        AcknowledgmentService
                                .requestAcknowledgment(reportId);
                    }
                })
                .addOnFailureListener(e -> {

                    Log.e(TAG, "Report submission failed", e);

                    callback.onFailure(
                            "Unable to submit your emergency report."
                    );
                });
    }

    /**
     * Checks whether a string is null, empty, or contains
     * only whitespace.
     *
     * @param value String to validate.
     * @return True if the string contains no meaningful text.
     */
    private boolean isEmpty(String value) {

        return value == null || value.trim().isEmpty();
    }
}
