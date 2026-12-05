package com.safesasti.app.data;

import android.util.Log;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.Transaction;

import com.safesasti.app.model.ReporterConductProfile;

import java.util.Map;

/**
 * Manages permanent reporter conduct records under the
 * Reporter Conduct Management System (RCMS).
 *
 * This repository is responsible for retrieving permanent
 * conduct profiles and preparing their updates within an
 * existing emergency report transaction.
 *
 * Unlike ReportRateLimitRepository, permanent conduct records
 * do not expire or reset after a reporting cooldown.
 *
 * Firestore collection:
 * reporterConductProfiles/{uid}
 *
 * Permanent conduct updates must be committed atomically
 * alongside the emergency report, voice recording, and
 * temporary reporting restriction state.
 *
 * This repository does not independently commit conduct updates.
 */
public final class ReporterConductRepository {

    // ============================================================
    // CONSTANTS
    // ============================================================

    private static final String TAG =
            "ReporterConductRepo";

    private static final String COLLECTION =
            "reporterConductProfiles";


    // ============================================================
    // FIREBASE SERVICES
    // ============================================================

    private final FirebaseAuth auth;

    private final FirebaseFirestore firestore;


    // ============================================================
    // CALLBACK INTERFACE
    // ============================================================

    /**
     * Callback used when retrieving a permanent conduct profile.
     */
    public interface ConductProfileCallback {

        /**
         * Called when the conduct profile has been
         * successfully retrieved and validated.
         *
         * @param profile Retrieved permanent conduct profile.
         */
        void onSuccess(ReporterConductProfile profile);

        /**
         * Called when the conduct profile could not be retrieved
         * or contains invalid data.
         *
         * @param message User-readable failure message.
         */
        void onFailure(String message);
    }


    // ============================================================
    // CONSTRUCTOR
    // ============================================================

    /**
     * Initializes the permanent reporter conduct repository.
     *
     * No Android Context is required because permanent conduct
     * records are not stored in SharedPreferences.
     */
    public ReporterConductRepository() {

        auth = FirebaseAuth.getInstance();

        firestore = FirebaseFirestore.getInstance();
    }


    // ============================================================
    // AUTHENTICATION HELPERS
    // ============================================================

    /**
     * Retrieves the currently authenticated user's Firebase UID.
     *
     * @return Firebase UID, or null if no user is authenticated.
     */
    private String getCurrentUid() {

        FirebaseUser user = auth.getCurrentUser();

        return user != null
                ? user.getUid()
                : null;
    }

    /**
     * Determines whether the specified UID belongs to the
     * currently authenticated user.
     *
     * This is a preliminary client-side ownership check.
     * Firestore Security Rules remain authoritative.
     *
     * @param uid Firebase UID to validate.
     * @return True if the authenticated user owns the UID.
     */
    private boolean isCurrentUser(String uid) {

        String currentUid = getCurrentUid();

        return currentUid != null
                && currentUid.equals(uid);
    }


    // ============================================================
    // FIRESTORE DOCUMENT REFERENCE
    // ============================================================

    /**
     * Retrieves the Firestore document reference associated
     * with a reporter's permanent conduct profile.
     *
     * Retrieving a document reference does not perform
     * a Firestore read or write.
     *
     * @param uid Firebase UID of the reporter.
     * @return Permanent conduct profile document reference.
     */
    public DocumentReference getReference(String uid) {

        if (uid == null
                || uid.trim().isEmpty()
                || uid.contains("/")) {

            throw new IllegalArgumentException(
                    "Invalid reporter UID."
            );
        }

        return firestore
                .collection(COLLECTION)
                .document(uid);
    }


    // ============================================================
    // PERMANENT CONDUCT PROFILE RETRIEVAL
    // ============================================================

    /**
     * Retrieves the authenticated reporter's permanent conduct
     * profile directly from Firestore.
     *
     * Source.SERVER is used to prevent outdated cached records
     * from being treated as authoritative.
     *
     * If the permanent conduct document does not exist,
     * an empty conduct profile is returned.
     *
     * This method does not create a Firestore document.
     *
     * @param callback Callback receiving the retrieval result.
     */
    public void getCurrentProfile(
            ConductProfileCallback callback
    ) {

        if (callback == null) {

            throw new IllegalArgumentException(
                    "Conduct profile callback cannot be null."
            );
        }

        String uid = getCurrentUid();

        if (uid == null) {

            callback.onFailure(
                    "No authenticated reporter was found."
            );

            return;
        }

        getReference(uid)
                .get(Source.SERVER)

                .addOnSuccessListener(document -> {

                    // Prevent returning another user's conduct
                    // profile if authentication changes while
                    // the Firestore request is being processed.
                    if (!isCurrentUser(uid)) {

                        callback.onFailure(
                                "Your authenticated session has changed."
                        );

                        return;
                    }

                    ReporterConductProfile profile;

                    try {

                        // Reject uncommitted local changes.
                        if (document.getMetadata()
                                .hasPendingWrites()) {

                            throw new IllegalStateException(
                                    "Conduct profile contains pending writes."
                            );
                        }

                        // Convert and validate the retrieved document.
                        profile =
                                ReporterConductProfile.fromDocument(
                                        document
                                );

                    } catch (RuntimeException e) {

                        Log.e(
                                TAG,
                                "Invalid permanent conduct profile.",
                                e
                        );

                        callback.onFailure(
                                "Unable to validate your conduct profile."
                        );

                        return;
                    }

                    Log.d(
                            TAG,
                            "Permanent conduct profile retrieved."
                    );

                    callback.onSuccess(profile);

                })

                .addOnFailureListener(e -> {

                    Log.e(
                            TAG,
                            "Failed to retrieve conduct profile.",
                            e
                    );

                    callback.onFailure(
                            "Unable to retrieve your conduct profile."
                    );
                });
    }


    // ============================================================
    // TRANSACTION-BASED PROFILE RETRIEVAL
    // ============================================================

    /**
     * Retrieves the permanent conduct profile within an existing
     * Firestore transaction.
     *
     * This ensures that concurrent report submissions cannot
     * overwrite or lose accumulated conduct statistics.
     *
     * Firestore automatically retries transactions when a
     * document read by the transaction is concurrently modified.
     *
     * IMPORTANT:
     *
     * This method must be called before any document writes
     * are scheduled within the transaction.
     *
     * @param transaction Existing Firestore transaction.
     * @param uid Firebase UID of the reporter.
     * @return Current permanent conduct profile.
     * @throws FirebaseFirestoreException If retrieval or
     *         profile validation fails.
     */
    public ReporterConductProfile readInTransaction(
            Transaction transaction,
            String uid
    ) throws FirebaseFirestoreException {

        if (transaction == null) {

            throw new IllegalArgumentException(
                    "Firestore transaction cannot be null."
            );
        }

        // Verify that the reporter owns the conduct profile.
        if (!isCurrentUser(uid)) {

            throw new FirebaseFirestoreException(
                    "RCMS_CONDUCT_SESSION_CHANGED",
                    FirebaseFirestoreException.Code.UNAUTHENTICATED
            );
        }

        DocumentReference reference =
                getReference(uid);

        // Retrieve the latest permanent conduct profile
        // as part of the existing atomic transaction.
        DocumentSnapshot document =
                transaction.get(reference);

        try {

            // A missing document produces an empty profile.
            //
            // An existing malformed document must not be
            // silently replaced with an empty profile.
            return ReporterConductProfile.fromDocument(
                    document
            );

        } catch (RuntimeException e) {

            Log.e(
                    TAG,
                    "Permanent conduct profile validation failed.",
                    e
            );

            throw new FirebaseFirestoreException(
                    "RCMS_INVALID_CONDUCT_PROFILE",
                    FirebaseFirestoreException.Code.FAILED_PRECONDITION
            );
        }
    }


    // ============================================================
    // TRANSACTION-BASED PROFILE UPDATE
    // ============================================================

    /**
     * Prepares and schedules the permanent conduct profile
     * update within an existing Firestore transaction.
     *
     * This method does not independently commit the transaction.
     *
     * The permanent conduct update succeeds only when the
     * emergency report, voice recording, and temporary RCMS
     * restriction state are also successfully committed.
     *
     * IMPORTANT:
     *
     * All transaction reads must be completed before calling
     * this method.
     *
     * @param transaction Existing Firestore transaction.
     * @param uid Firebase UID of the reporter.
     * @param currentProfile Previously retrieved conduct profile.
     * @param nextReports Accepted report count in the current cycle.
     * @param reportId ID of the emergency report being submitted.
     * @throws FirebaseFirestoreException If the conduct update
     *         cannot be prepared.
     */
    public void writeInTransaction(
            Transaction transaction,
            String uid,
            ReporterConductProfile currentProfile,
            int nextReports,
            String reportId
    ) throws FirebaseFirestoreException {

        if (transaction == null) {

            throw new IllegalArgumentException(
                    "Firestore transaction cannot be null."
            );
        }

        // Prevent conduct updates after an authentication change.
        if (!isCurrentUser(uid)) {

            throw new FirebaseFirestoreException(
                    "RCMS_CONDUCT_SESSION_CHANGED",
                    FirebaseFirestoreException.Code.UNAUTHENTICATED
            );
        }

        // The profile must have been retrieved within
        // the same Firestore transaction.
        if (currentProfile == null) {

            throw new FirebaseFirestoreException(
                    "RCMS_CONDUCT_PROFILE_REQUIRED",
                    FirebaseFirestoreException.Code.FAILED_PRECONDITION
            );
        }

        Map<String, Object> conductData;

        try {

            // Calculate the next permanent conduct state
            // using the accepted report count.
            conductData =
                    currentProfile.createNextReportData(
                            nextReports,
                            reportId
                    );

        } catch (RuntimeException e) {

            Log.e(
                    TAG,
                    "Unable to prepare permanent conduct update.",
                    e
            );

            throw new FirebaseFirestoreException(
                    "RCMS_CONDUCT_UPDATE_FAILED",
                    FirebaseFirestoreException.Code.FAILED_PRECONDITION
            );
        }

        DocumentReference reference =
                getReference(uid);

        // Schedule the permanent conduct document write.
        //
        // transaction.set() creates the document when it
        // does not exist and replaces its data when it exists.
        //
        // Firestore Security Rules validate every permanent
        // counter transition and prevent unauthorized modifications.
        transaction.set(
                reference,
                conductData
        );

        // Do not trigger notifications or other external
        // operations here because Firestore may retry
        // the transaction.
    }
}