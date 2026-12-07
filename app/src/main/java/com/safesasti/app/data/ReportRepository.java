package com.safesasti.app.data;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.content.Context;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.Source;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.installations.FirebaseInstallations;

import com.safesasti.app.model.ConductStatus;
import com.safesasti.app.model.ReportRateLimit;
import com.safesasti.app.model.ReporterConductProfile;
import com.safesasti.app.model.EmergencyReport;
import com.safesasti.app.model.ReportAudio;
import com.safesasti.app.model.SOSMode;
import com.safesasti.app.BuildConfig;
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
 * user profiles, preparing audio recordings, enforcing reporting
 * restrictions, and maintaining permanent reporter conduct records.
 *
 * Every accepted emergency report requires four documents
 * to be committed within a single atomic Firestore transaction:
 *
 * 1. Emergency report metadata.
 * 2. Emergency voice recording.
 * 3. Temporary RCMS reporting restriction state.
 * 4. Permanent reporter conduct profile.
 *
 * Firestore Security Rules independently validate each document
 * and enforce the Reporter Conduct Management System policy.
 */
public class ReportRepository {

    // ============================================================
    // CONSTANTS
    // ============================================================

    private static final String TAG = "ReportRepository";


    // ============================================================
    // FIREBASE SERVICES AND REPOSITORIES
    // ============================================================

    private final FirebaseAuth firebaseAuth;

    private final FirebaseFirestore firestore;

    // Manages temporary reporting restrictions and trusted time.
    private final ReportRateLimitRepository rateLimitRepository;

    // Manages permanent reporter conduct statistics.
    private final ReporterConductRepository conductRepository;

    // Allows background operations to return execution to the UI thread.
    private final Handler mainHandler =
            new Handler(Looper.getMainLooper());


    // ============================================================
    // CALLBACK INTERFACE
    // ============================================================

    /**
     * Communicates submission results to the calling activity.
     */
    public interface ReportCallback {

        /**
         * Called when Firestore successfully commits the report,
         * audio, temporary restrictions, and permanent conduct profile.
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


    // ============================================================
    // CONSTRUCTOR
    // ============================================================

    /**
     * Initializes Firebase services and the repositories used
     * for emergency report submissions.
     *
     * @param context Android application or activity context.
     */
    public ReportRepository(Context context) {

        firebaseAuth = FirebaseAuth.getInstance();

        firestore = FirebaseFirestore.getInstance();

        rateLimitRepository =
                new ReportRateLimitRepository(context);

        conductRepository =
                new ReporterConductRepository();
    }


    // ============================================================
    // REPORT IDENTIFICATION
    // ============================================================

    /**
     * Generates a unique Firestore document ID without creating
     * a document in the database.
     *
     * The same ID is used for the report and its audio document
     * and is retained during submission retries.
     *
     * The ID also associates temporary restrictions and permanent
     * conduct updates with the accepted emergency report.
     *
     * @return Unique report identifier.
     */
    public String generateReportId() {

        return firestore.collection("reports")
                .document()
                .getId();
    }


    // ============================================================
    // EMERGENCY REPORT SUBMISSION
    // ============================================================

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
            ReportCallback callback
    ) {

        // Ensure an emergency category has been selected.
        if (emergencyType == null) {

            callback.onFailure(
                    "Invalid emergency category."
            );

            return;
        }

        // Reject missing IDs and IDs containing document
        // path separators or exceeding the permitted length.
        if (reportId == null
                || reportId.trim().isEmpty()
                || reportId.length() > 128
                || reportId.contains("/")) {

            callback.onFailure(
                    "Invalid report identification."
            );

            return;
        }

        // Ensure the recording exists and contains data.
        if (audioFile == null
                || !audioFile.isFile()
                || audioFile.length() <= 0) {

            callback.onFailure(
                    "Invalid voice recording."
            );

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

        // Reject submissions during a locally cached cooldown
        // or when authoritative reporting state is unavailable.
        //
        // Avoid unnecessary Firestore reads and audio preparation.
        if (!rateLimitRepository.canSubmitReport()) {

            callback.onFailure(
                    getRestrictionMessage()
            );

            return;
        }

        // Retrieve the latest verified profile directly from Firestore
        // instead of relying on potentially outdated cached information.
        firestore.collection("users")
                .document(uid)
                .get(Source.SERVER)

                .addOnSuccessListener(document -> {

                    // Revalidate the authenticated session after
                    // retrieving the reporter's user profile.
                    if (!isCurrentUser(uid)) {

                        callback.onFailure(
                                "Your authentication session has changed."
                        );

                        return;
                    }

                    if (!document.exists()) {

                        callback.onFailure(
                                "Your user profile could not be found."
                        );

                        return;
                    }

                    String identificationNumber =
                            document.getString(
                                    "identificationNumber"
                            );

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

                    Log.e(
                            TAG,
                            "Profile retrieval failed",
                            e
                    );

                    callback.onFailure(
                            "Unable to retrieve your user profile. "
                                    + "Please check your connection or account access."
                    );
                });
    }


    // ============================================================
    // AUDIO PREPARATION
    // ============================================================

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
            ReportCallback callback
    ) {

        new Thread(() -> {

            try {

                // Read the existing audio file as binary data.
                byte[] audioBytes =
                        readAudioBytes(audioFile);

                // Prepare the binary data and associated audio metadata.
                ReportAudio reportAudio =
                        new ReportAudio(uid, audioBytes);

                mainHandler.post(() -> {

                    // Revalidate the authentication session in case
                    // the account changed during audio preparation.
                    if (!isCurrentUser(uid)) {

                        callback.onFailure(
                                "Your authentication session has changed."
                        );

                        return;
                    }

                    // Submit the prepared report and audio together.
                    saveReport(
                            reportId,
                            uid,
                            report,
                            reportAudio,
                            callback
                    );
                });

            } catch (IOException | IllegalArgumentException e) {

                Log.e(
                        TAG,
                        "Audio preparation failed",
                        e
                );

                // Deliver the error callback on the main thread.
                mainHandler.post(() ->
                        callback.onFailure(
                                "Unable to prepare your voice recording."
                        )
                );
            }

        }, "ReportAudioWorker").start();
    }


    // ============================================================
    // AUDIO BINARY CONVERSION
    // ============================================================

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

            // Read the file in chunks instead of loading
            // it all at once.
            while ((bytesRead = input.read(buffer)) != -1) {

                totalBytes += bytesRead;

                // Recheck the size limit while reading to prevent
                // oversized recordings from being loaded into memory.
                if (totalBytes > ReportAudio.MAX_AUDIO_SIZE_BYTES) {

                    throw new IOException(
                            "Audio exceeds maximum file size."
                    );
                }

                output.write(
                        buffer,
                        0,
                        bytesRead
                );
            }

            return output.toByteArray();
        }
    }


    // ============================================================
    // FIREBASE INSTALLATION IDENTIFICATION
    // ============================================================

    /**
     * Retrieves the Firebase Installation ID before saving
     * the emergency report and its associated audio.
     *
     * Notification registration failures must not prevent
     * emergency report submission.
     *
     * The original reporter UID is retained throughout
     * the asynchronous operation to prevent account mismatches.
     *
     * @param reportId Unique emergency report identifier.
     * @param uid Original authenticated reporter UID.
     * @param report Prepared emergency report metadata.
     * @param reportAudio Prepared emergency voice recording.
     * @param callback Receives the submission result.
     */
    private void saveReport(
            String reportId,
            String uid,
            EmergencyReport report,
            ReportAudio reportAudio,
            ReportCallback callback
    ) {
        if (BuildConfig.ESCALATION_EMULATOR) {
            commitReport(reportId, uid, report, reportAudio, null, callback);
            return;
        }

        // Retrieve the installation ID asynchronously.
        FirebaseInstallations.getInstance()
                .getId()

                .addOnCompleteListener(task -> {

                    // Ensure the original reporter is still
                    // authenticated after retrieving the installation ID.
                    if (!isCurrentUser(uid)) {

                        callback.onFailure(
                                "Your authentication session has changed."
                        );

                        return;
                    }

                    String installationId = null;

                    if (task.isSuccessful()) {

                        installationId = task.getResult();

                    } else {

                        Log.w(
                                TAG,
                                "Unable to retrieve FCM Installation ID",
                                task.getException()
                        );
                    }

                    commitReport(
                            reportId,
                            uid,
                            report,
                            reportAudio,
                            installationId,
                            callback
                    );
                });
    }


    // ============================================================
    // ATOMIC EMERGENCY REPORT TRANSACTION
    // ============================================================

    /**
     * Atomically commits emergency report metadata, audio,
     * temporary reporting restrictions, and permanent conduct records.
     *
     * The transaction first retrieves the latest temporary RCMS
     * state and permanent reporter conduct profile.
     *
     * All document reads must be completed before scheduling
     * any document writes.
     *
     * Firestore Security Rules independently validate the
     * reporting restriction policy and permanent counter transitions.
     *
     * If any document fails validation, the entire transaction fails.
     *
     * @param reportId Unique emergency report identifier.
     * @param uid Original authenticated reporter UID.
     * @param report Prepared emergency report metadata.
     * @param reportAudio Prepared emergency voice recording.
     * @param installationId Optional Firebase Installation ID.
     * @param callback Receives the submission result.
     */
    private void commitReport(
            String reportId,
            String uid,
            EmergencyReport report,
            ReportAudio reportAudio,
            String installationId,
            ReportCallback callback
    ) {

        // Prevent report submission if the authenticated
        // account changed during report preparation.
        if (!isCurrentUser(uid)) {

            callback.onFailure(
                    "Your authentication session has changed."
            );

            return;
        }

        // Recheck local restrictions immediately
        // before initiating the transaction.
        if (!rateLimitRepository.canSubmitReport()) {

            callback.onFailure(
                    getRestrictionMessage()
            );

            return;
        }


        // ========================================================
        // FIRESTORE DOCUMENT REFERENCES
        // ========================================================

        DocumentReference reportReference =
                firestore.collection("reports")
                        .document(reportId);

        DocumentReference audioReference =
                firestore.collection("reportAudio")
                        .document(reportId);

        DocumentReference rateLimitReference =
                rateLimitRepository.getReference(uid);

        Map<String, Object> reportData =
                new HashMap<>(report.toMap());

        // Preserve notification routing information.
        if (!isEmpty(installationId)) {

            reportData.put(
                    "fcmInstallationId",
                    installationId
            );
        }


        // ========================================================
        // BEGIN ATOMIC TRANSACTION
        // ========================================================

        firestore.runTransaction(transaction -> {

            // Revalidate the authenticated reporter because
            // Firestore may automatically retry this transaction.
            if (!isCurrentUser(uid)) {

                throw new FirebaseFirestoreException(
                        "RCMS_CONDUCT_SESSION_CHANGED",
                        FirebaseFirestoreException.Code.UNAUTHENTICATED
                );
            }


            // ====================================================
            // PHASE 1: RETRIEVE TEMPORARY RESTRICTION STATE
            // ====================================================

            DocumentSnapshot rateLimitDocument =
                    transaction.get(rateLimitReference);

            int previousReports = 0;


            // ====================================================
            // PHASE 2: VALIDATE TRUSTED SERVER TIME
            // ====================================================

            // Obtain the estimated authoritative server time.
            //
            // Never use the device wall clock for reporting
            // restrictions or reporting cycle recovery.
            long now =
                    rateLimitRepository
                            .getTrustedCurrentTimeMillis();

            // Prevent submission when a trusted time
            // reference is unavailable.
            if (now <= 0L) {

                throw new FirebaseFirestoreException(
                        "RCMS_TIME_SYNC_REQUIRED",
                        FirebaseFirestoreException.Code.FAILED_PRECONDITION
                );
            }


            // ====================================================
            // PHASE 3: VALIDATE REPORTING ELIGIBILITY
            // ====================================================

            if (rateLimitDocument.exists()) {

                Long storedReports =
                        rateLimitDocument.getLong(
                                "reportsUsed"
                        );

                Long cooldownSeconds =
                        rateLimitDocument.getLong(
                                "cooldownSeconds"
                        );

                Timestamp lastReportTimestamp =
                        rateLimitDocument.getTimestamp(
                                "lastReportAt"
                        );

                // Reject malformed temporary restriction records.
                if (storedReports == null
                        || storedReports < 1
                        || storedReports > 10
                        || cooldownSeconds == null
                        || cooldownSeconds < 0
                        || cooldownSeconds > 86400
                        || lastReportTimestamp == null) {

                    throw new FirebaseFirestoreException(
                            "Invalid reporting restriction information.",
                            FirebaseFirestoreException.Code.FAILED_PRECONDITION
                    );
                }

                previousReports =
                        storedReports.intValue();

                long lastReportAt =
                        lastReportTimestamp.toDate()
                                .getTime();

                long lockedUntil =
                        lastReportAt
                                + cooldownSeconds * 1000L;

                // Preliminary cooldown check.
                //
                // Security Rules enforce the actual
                // expiration using authoritative server time.
                if (now < lockedUntil) {

                    throw new FirebaseFirestoreException(
                            "RCMS_COOLDOWN_ACTIVE",
                            FirebaseFirestoreException.Code.FAILED_PRECONDITION
                    );
                }

                // Check whether the reporting cycle
                // is eligible for automatic recovery.
                //
                // Only the temporary reporting cycle resets.
                // Permanent conduct statistics remain unchanged.
                long resetSeconds;
                try {
                    resetSeconds = ReportRateLimit.readInactivityResetSeconds(previousReports,
                            rateLimitDocument.contains("inactivityResetSeconds"),
                            rateLimitDocument.get("inactivityResetSeconds"));
                } catch (IllegalArgumentException invalidDuration) {
                    throw new FirebaseFirestoreException("Invalid inactivity reset duration.",
                            FirebaseFirestoreException.Code.FAILED_PRECONDITION);
                }
                if (ReportRateLimit.hasInactivityExpired(now, lastReportAt, resetSeconds)) {

                    previousReports = 0;
                }
            }

            int nextReports = previousReports + 1;

            // Prevent an invalid reporting cycle.
            if (nextReports > 10) {

                throw new FirebaseFirestoreException(
                        "RCMS_SUSPENSION_ACTIVE",
                        FirebaseFirestoreException.Code.FAILED_PRECONDITION
                );
            }


            // ====================================================
            // PHASE 4: RETRIEVE PERMANENT CONDUCT PROFILE
            // ====================================================

            // Retrieve permanent statistics only after the
            // preliminary reporting eligibility checks succeed.
            //
            // This avoids unnecessary conduct profile reads
            // when the reporter is still restricted.
            //
            // The profile must be retrieved within the same
            // transaction to prevent lost counter updates.
            ReporterConductProfile currentConductProfile =
                    conductRepository.readInTransaction(
                            transaction,
                            uid
                    );

            // All Firestore transaction reads are now complete.
            //
            // No additional transaction.get() operations
            // may occur after document writes are scheduled.


            // ====================================================
            // PHASE 5: CALCULATE TEMPORARY RESTRICTION STATE
            // ====================================================

            ConductStatus nextStatus =
                    ReportRateLimit.getStatus(
                            nextReports
                    );

            long nextCooldownSeconds =
                    ReportRateLimit.getCooldownMillis(
                            nextReports
                    ) / 1000L;

            boolean adaptiveReset = BuildConfig.ADAPTIVE_RCMS;
            if (!adaptiveReset && rateLimitDocument.contains("inactivityResetSeconds")) {
                throw new FirebaseFirestoreException("Adaptive reporting requires an updated build.",
                        FirebaseFirestoreException.Code.FAILED_PRECONDITION);
            }

            // Construct the new temporary restriction state.
            Map<String, Object> rateLimitData =
                    new HashMap<>();

            rateLimitData.put(
                    "restrictionLevel",
                    nextStatus.getLevel()
            );

            rateLimitData.put(
                    "conductStatus",
                    nextStatus.name()
            );

            rateLimitData.put(
                    "reportsUsed",
                    nextReports
            );

            rateLimitData.put(
                    "cooldownSeconds",
                    nextCooldownSeconds
            );

            if (adaptiveReset) {
                rateLimitData.put("inactivityResetSeconds",
                        ReportRateLimit.getInactivityResetSeconds(nextReports));
            }

            rateLimitData.put(
                    "lastReportAt",
                    FieldValue.serverTimestamp()
            );

            rateLimitData.put(
                    "lastReportId",
                    reportId
            );


            // ====================================================
            // PHASE 6: SCHEDULE ATOMIC DOCUMENT WRITES
            // ====================================================

            // Document 1:
            // Emergency report metadata.
            transaction.set(
                    reportReference,
                    reportData
            );

            // Document 2:
            // Emergency voice recording.
            transaction.set(
                    audioReference,
                    reportAudio.toMap()
            );

            // Document 3:
            // Temporary RCMS reporting restriction state.
            transaction.set(
                    rateLimitReference,
                    rateLimitData
            );

            // Document 4:
            // Permanent reporter conduct statistics.
            //
            // The repository calculates and schedules the
            // permanent conduct update without initiating
            // a separate Firestore transaction.
            //
            // Permanent reporting statistics are protected
            // against unauthorized modifications through
            // Firestore Security Rules.
            conductRepository.writeInTransaction(
                    transaction,
                    uid,
                    currentConductProfile,
                    nextReports,
                    reportId
            );

            // All four documents must succeed together.
            //
            // Do not update local caches, send notifications,
            // or perform other external operations here.
            //
            // Firestore may automatically retry this transaction.
            return nextReports;


            // ========================================================
            // TRANSACTION SUCCESS
            // ========================================================

        }).addOnSuccessListener(nextReports -> {

            // The four-document transaction has been
            // successfully committed to Firestore.
            //
            // Permanent conduct statistics have already
            // been updated as part of the atomic transaction.

            ConductStatus status =
                    ReportRateLimit.getStatus(
                            nextReports
                    );

            long cooldownSeconds =
                    ReportRateLimit.getCooldownMillis(
                            nextReports
                    ) / 1000L;

            // Obtain a provisional report timestamp using
            // the trusted server time reference instead
            // of the device's manipulable wall clock.
            long trustedReportTime =
                    rateLimitRepository
                            .getTrustedCurrentTimeMillis();

            // Immediately initialize the local cooldown
            // using the trusted time reference.
            //
            // The provisional timestamp will be replaced
            // with the actual Firestore timestamp during
            // restriction synchronization.
            if (isCurrentUser(uid)) {

                if (trustedReportTime > 0L) {

                    rateLimitRepository.updateCache(
                            uid,
                            status.getLevel(),
                            nextReports,
                            cooldownSeconds,
                            trustedReportTime,
                            BuildConfig.ADAPTIVE_RCMS
                                    ? ReportRateLimit.getInactivityResetSeconds(nextReports)
                                    : ReportRateLimit.RECOVERY_PERIOD / 1000L
                    );

                } else {

                    Log.w(
                            TAG,
                            "Trusted time unavailable after report submission."
                    );
                }
            }

            Log.d(
                    TAG,
                    "Report and permanent conduct profile committed. "
                            + "RCMS status: "
                            + status.name()
                            + ", reports used: "
                            + nextReports
            );

            // Confirm successful report submission.
            //
            // This callback is invoked only after Firestore
            // successfully commits all four documents.
            callback.onSuccess(reportId);

            // Avoid initiating account-specific operations
            // if the authentication session has changed.
            if (!isCurrentUser(uid)) {

                Log.w(
                        TAG,
                        "Session changed after successful report submission."
                );

                return;
            }

            // Preserve the existing acknowledgment service.
            //
            // Notifications are requested only after the
            // transaction has successfully committed.
            if (!isEmpty(installationId)) {

                AcknowledgmentService
                        .requestAcknowledgment(reportId);
            }

            // Retrieve the authoritative server timestamp.
            synchronizeRateLimit();


            // ========================================================
            // TRANSACTION FAILURE
            // ========================================================

        }).addOnFailureListener(e -> {

            Log.e(
                    TAG,
                    "Report transaction failed",
                    e
            );

            handleTransactionFailure(
                    uid,
                    e,
                    callback
            );
        });
    }


    // ============================================================
    // TRANSACTION FAILURE HANDLING
    // ============================================================

    /**
     * Handles failed emergency report transactions.
     *
     * Temporary reporting restriction failures trigger
     * authoritative restriction synchronization.
     *
     * Permanent conduct validation failures are logged
     * separately to assist with troubleshooting.
     *
     * A failed transaction does not increment permanent
     * conduct counters or temporary reporting statistics.
     *
     * @param uid Original authenticated reporter UID.
     * @param exception Transaction failure exception.
     * @param callback Receives the submission failure.
     */
    private void handleTransactionFailure(
            String uid,
            Exception exception,
            ReportCallback callback
    ) {

        // Prevent synchronization using a different account.
        if (!isCurrentUser(uid)) {

            callback.onFailure(
                    "Your authentication session has changed."
            );

            return;
        }

        String message = exception.getMessage();


        // ========================================================
        // AUTHENTICATION FAILURE
        // ========================================================

        if ("RCMS_CONDUCT_SESSION_CHANGED".equals(message)) {

            callback.onFailure(
                    "Your authentication session has changed."
            );

            return;
        }


        // ========================================================
        // PERMANENT CONDUCT VALIDATION FAILURE
        // ========================================================

        if ("RCMS_INVALID_CONDUCT_PROFILE".equals(message)
                || "RCMS_CONDUCT_PROFILE_REQUIRED".equals(message)
                || "RCMS_CONDUCT_UPDATE_FAILED".equals(message)) {

            Log.e(
                    TAG,
                    "Permanent conduct validation failed: "
                            + message
            );

            /// Do not reset or overwrite malformed permanent
            // conduct records because this could erase
            // accumulated reporting and restriction statistics.
            callback.onFailure(
                    "Unable to validate your reporting records. "
                            + "Please contact authorized school personnel."
            );

            return;
        }


        // ========================================================
        // TRUSTED TIME SYNCHRONIZATION FAILURE
        // ========================================================

        if ("RCMS_TIME_SYNC_REQUIRED".equals(message)) {

            Log.w(
                    TAG,
                    "Trusted server time synchronization required."
            );

            synchronizeAfterFailure(
                    uid,
                    true,
                    callback
            );

            return;
        }


        // ========================================================
        // REPORTING RESTRICTION FAILURE
        // ========================================================

        boolean permissionDenied =
                exception instanceof FirebaseFirestoreException
                        && ((FirebaseFirestoreException) exception)
                        .getCode()
                        == FirebaseFirestoreException.Code.PERMISSION_DENIED;

        if ("RCMS_COOLDOWN_ACTIVE".equals(message)
                || "RCMS_SUSPENSION_ACTIVE".equals(message)
                || permissionDenied) {

            synchronizeAfterFailure(
                    uid,
                    false,
                    callback
            );

            return;
        }


        // ========================================================
        // GENERAL TRANSACTION FAILURE
        // ========================================================

        callback.onFailure(
                "Unable to submit your emergency report."
        );
    }


    // ============================================================
    // RESTRICTION SYNCHRONIZATION AFTER FAILURE
    // ============================================================

    /**
     * Retrieves authoritative reporting restrictions after
     * a failed emergency report transaction.
     *
     * Fresh trusted-time synchronization is performed when
     * the existing trusted time reference is unavailable.
     *
     * No emergency report is automatically resubmitted.
     *
     * @param uid Original authenticated reporter UID.
     * @param forceFreshTime Whether fresh trusted time is required.
     * @param callback Receives the submission failure.
     */
    private void synchronizeAfterFailure(
            String uid,
            boolean forceFreshTime,
            ReportCallback callback
    ) {

        ReportRateLimitRepository.RateLimitCallback syncCallback =
                new ReportRateLimitRepository.RateLimitCallback() {

                    @Override
                    public void onSuccess() {

                        // Ensure the original authenticated
                        // reporter still owns the synchronized state.
                        if (!isCurrentUser(uid)) {

                            callback.onFailure(
                                    "Your authentication session has changed."
                            );

                            return;
                        }

                        // Display the remaining cooldown if
                        // authoritative restrictions are active.
                        if (rateLimitRepository.isCooldownActive()) {

                            callback.onFailure(
                                    getRestrictionMessage()
                            );

                        } else if (
                                rateLimitRepository.requiresSynchronization()
                        ) {

                            callback.onFailure(
                                    "Unable to verify reporting restrictions."
                            );

                        } else {

                            callback.onFailure(
                                    "Unable to submit your emergency report. "
                                            + "Please try again."
                            );
                        }
                    }

                    @Override
                    public void onFailure(String message) {

                        Log.w(
                                TAG,
                                "Restriction verification failed: "
                                        + message
                        );

                        callback.onFailure(
                                "Unable to verify reporting restrictions."
                        );
                    }
                };

        // Obtain fresh trusted server time when explicitly
        // required or when the current reference is invalid.
        if (forceFreshTime
                || !rateLimitRepository.hasTrustedTime()) {

            rateLimitRepository.synchronizeFresh(
                    syncCallback
            );

        } else {

            rateLimitRepository.synchronize(
                    syncCallback
            );
        }
    }


    // ============================================================
    // POST-SUBMISSION RESTRICTION SYNCHRONIZATION
    // ============================================================

    /**
     * Synchronizes the locally cached reporting restrictions
     * following a successful report submission.
     *
     * Retrieves a fresh trusted server time reference and
     * the authoritative restriction document from Firestore.
     *
     * This replaces the provisional report timestamp with
     * the actual committed server-generated timestamp.
     *
     * Permanent conduct statistics do not require another
     * read because they were already updated within the
     * successful emergency report transaction.
     */
    private void synchronizeRateLimit() {

        rateLimitRepository.synchronizeFresh(
                new ReportRateLimitRepository.RateLimitCallback() {

                    @Override
                    public void onSuccess() {

                        Log.d(
                                TAG,
                                "Reporting restrictions synchronized."
                        );
                    }

                    @Override
                    public void onFailure(String message) {

                        Log.w(
                                TAG,
                                "Restriction synchronization failed: "
                                        + message
                        );
                    }
                }
        );
    }


    // ============================================================
    // REPORTING RESTRICTION MESSAGE
    // ============================================================

    /**
     * Generates a reporting restriction message using
     * the locally cached cooldown.
     *
     * If authoritative reporting information is unavailable,
     * a verification message is returned instead of displaying
     * an inaccurate cooldown duration.
     *
     * @return User-readable reporting restriction message.
     */
    private String getRestrictionMessage() {

        // Avoid displaying a misleading countdown when
        // trusted server time or restriction state is unavailable.
        if (rateLimitRepository.requiresSynchronization()) {

            return "Reporting restrictions are being verified. "
                    + "Please check your connection and try again.";
        }

        long remainingMillis =
                rateLimitRepository
                        .getRemainingCooldownMillis();

        long totalSeconds =
                (remainingMillis + 999L) / 1000L;

        long hours =
                totalSeconds / 3600L;

        long minutes =
                (totalSeconds % 3600L) / 60L;

        long seconds =
                totalSeconds % 60L;

        String remainingTime;

        if (hours > 0) {

            remainingTime =
                    hours + "h "
                            + minutes + "m "
                            + seconds + "s";

        } else if (minutes > 0) {

            remainingTime =
                    minutes + "m "
                            + seconds + "s";

        } else {

            remainingTime =
                    seconds + "s";
        }

        // Distinguish a full reporting suspension
        // from an ordinary reporting cooldown.
        if (rateLimitRepository.isFullySuspended()) {

            return "Your reporting privileges are temporarily "
                    + "suspended. Remaining time: "
                    + remainingTime + ".";
        }

        return "Reporting is temporarily restricted. "
                + "Please wait "
                + remainingTime + ".";
    }


    // ============================================================
    // AUTHENTICATION VALIDATION
    // ============================================================

    /**
     * Determines whether the specified UID belongs to
     * the currently authenticated Firebase user.
     *
     * Used to prevent account mismatches during asynchronous
     * report preparation and transaction operations.
     *
     * Firestore Security Rules remain authoritative.
     *
     * @param uid Original authenticated reporter UID.
     * @return True if the authentication session matches.
     */
    private boolean isCurrentUser(String uid) {

        FirebaseUser currentUser =
                firebaseAuth.getCurrentUser();

        return currentUser != null
                && currentUser.getUid().equals(uid);
    }


    // ============================================================
    // STRING VALIDATION
    // ============================================================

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
