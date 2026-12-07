package com.safesasti.app.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;

import com.safesasti.app.model.ConductStatus;
import com.safesasti.app.model.ReportRateLimit;

import java.util.HashMap;
import java.util.Map;

/**
 * Manages authoritative reporting restrictions,
 * trusted server time, and locally cached
 * reporter conduct information.
 *
 * Trusted time is obtained from Firestore and
 * maintained locally using SystemClock.elapsedRealtime().
 *
 * Manual changes to the device's date and time
 * must not affect reporting cooldowns.
 *
 * Firestore Security Rules remain responsible
 * for authoritative restriction enforcement.
 */
public class ReportRateLimitRepository {

    private static final String TAG =
            "ReportRateLimitRepository";

    private static final String COLLECTION =
            "reportRateLimits";

    private static final String TIME_COLLECTION =
            "serverTimeSync";

    private static final String PREFS_NAME =
            "report_rate_limit_cache";

    // Invalid or unavailable trusted time.
    private static final long INVALID_TIME = -1L;

    // Invalid or unavailable Android boot count.
    private static final int INVALID_BOOT_COUNT = -1;

    private final Context context;
    private final FirebaseAuth firebaseAuth;
    private final FirebaseFirestore firestore;
    private final SharedPreferences preferences;

    /**
     * Initializes the reporting restriction repository.
     *
     * @param context Application or activity context.
     */
    public ReportRateLimitRepository(Context context) {

        this.context = context.getApplicationContext();

        firebaseAuth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();

        preferences = this.context.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
        );
    }

    /**
     * Communicates synchronization results.
     */
    public interface RateLimitCallback {

        /**
         * Called when synchronization succeeds.
         */
        void onSuccess();

        /**
         * Called when synchronization fails.
         *
         * @param message Description of the failure.
         */
        void onFailure(String message);
    }

    /**
     * Retrieves the authenticated user's UID.
     *
     * @return Firebase UID or null if unauthenticated.
     */
    private String getCurrentUid() {

        FirebaseUser user = firebaseAuth.getCurrentUser();

        return user != null ? user.getUid() : null;
    }

    /**
     * Generates an account-specific cache key.
     *
     * @param uid Firebase user UID.
     * @param field Cached field name.
     * @return Unique preference key.
     */
    private String key(String uid, String field) {

        return uid + "_" + field;
    }

    /**
     * Returns the user's rate-limit document reference.
     *
     * @param uid Firebase user UID.
     * @return Firestore document reference.
     */
    public DocumentReference getReference(String uid) {

        return firestore.collection(COLLECTION)
                .document(uid);
    }

    /**
     * Returns the user's trusted time document reference.
     *
     * @param uid Firebase user UID.
     * @return Firestore time synchronization reference.
     */
    private DocumentReference getTimeReference(String uid) {

        return firestore.collection(TIME_COLLECTION)
                .document(uid);
    }

    // ========================================================
    // DEVICE BOOT VALIDATION
    // ========================================================

    /**
     * Retrieves the Android system boot count.
     *
     * The boot count changes whenever the device restarts.
     * This prevents an elapsedRealtime reference from a
     * previous boot from being incorrectly reused.
     *
     * @return Current boot count or INVALID_BOOT_COUNT.
     */
    private int getCurrentBootCount() {

        try {

            return Settings.Global.getInt(
                    context.getContentResolver(),
                    Settings.Global.BOOT_COUNT,
                    INVALID_BOOT_COUNT
            );

        } catch (Exception e) {

            Log.w(
                    TAG,
                    "Unable to retrieve device boot count",
                    e
            );

            return INVALID_BOOT_COUNT;
        }
    }

    // ========================================================
    // TRUSTED SERVER TIME
    // ========================================================

    /**
     * Stores a trusted server timestamp together with
     * the current monotonic clock reference.
     *
     * The reference is stored per authenticated account.
     *
     * @param uid Firebase user UID.
     * @param serverTimeMillis Confirmed server timestamp.
     */
    private void cacheTrustedTime(
            String uid,
            long serverTimeMillis) {

        if (uid == null
                || !uid.equals(getCurrentUid())
                || serverTimeMillis <= 0L) {

            throw new IllegalArgumentException(
                    "Invalid trusted time reference."
            );
        }

        preferences.edit()

                .putLong(
                        key(uid, "trustedServerTime"),
                        serverTimeMillis
                )

                .putLong(
                        key(uid, "trustedElapsedTime"),
                        SystemClock.elapsedRealtime()
                )

                .putInt(
                        key(uid, "trustedBootCount"),
                        getCurrentBootCount()
                )

                .putBoolean(
                        key(uid, "trustedTimeInitialized"),
                        true
                )

                .apply();
    }

    /**
     * Determines whether the cached trusted time reference
     * remains valid during the current device boot.
     *
     * A reference from a previous boot must not be reused.
     *
     * @return True if trusted time is available.
     */
    public boolean hasTrustedTime() {

        String uid = getCurrentUid();

        if (uid == null) {
            return false;
        }

        boolean initialized = preferences.getBoolean(
                key(uid, "trustedTimeInitialized"),
                false
        );

        if (!initialized) {
            return false;
        }

        int cachedBootCount = preferences.getInt(
                key(uid, "trustedBootCount"),
                INVALID_BOOT_COUNT
        );

        int currentBootCount = getCurrentBootCount();

        // Reject references when the boot session
        // cannot be reliably identified.
        if (currentBootCount == INVALID_BOOT_COUNT
                || cachedBootCount != currentBootCount) {

            return false;
        }

        long cachedElapsedTime = preferences.getLong(
                key(uid, "trustedElapsedTime"),
                INVALID_TIME
        );

        long cachedServerTime = preferences.getLong(
                key(uid, "trustedServerTime"),
                INVALID_TIME
        );

        long currentElapsedTime =
                SystemClock.elapsedRealtime();

        return cachedServerTime > 0L
                && cachedElapsedTime >= 0L
                && currentElapsedTime >= cachedElapsedTime;
    }

    /**
     * Calculates the estimated current server time
     * without using the device's wall clock.
     *
     * Trusted server time is advanced using the
     * elapsed monotonic time since synchronization.
     *
     * @return Estimated server time in milliseconds,
     *         or INVALID_TIME when unavailable.
     */
    public long getTrustedCurrentTimeMillis() {

        String uid = getCurrentUid();

        if (uid == null || !hasTrustedTime()) {
            return INVALID_TIME;
        }

        long serverTime = preferences.getLong(
                key(uid, "trustedServerTime"),
                INVALID_TIME
        );

        long elapsedAtSync = preferences.getLong(
                key(uid, "trustedElapsedTime"),
                INVALID_TIME
        );

        long elapsedSinceSync =
                SystemClock.elapsedRealtime()
                        - elapsedAtSync;

        return serverTime + elapsedSinceSync;
    }

    /**
     * Requests a fresh authoritative timestamp
     * from Firestore.
     *
     * The timestamp is generated by Firestore,
     * not by the Android device.
     *
     * This operation requires one document write
     * and one document retrieval, excluding
     * security rule dependent reads.
     *
     * @param callback Synchronization result listener.
     */
    public void synchronizeTrustedTime(
            RateLimitCallback callback) {

        String uid = getCurrentUid();

        if (uid == null) {

            callback.onFailure(
                    "Your account could not be authenticated."
            );

            return;
        }

        DocumentReference timeReference =
                getTimeReference(uid);

        Map<String, Object> timeData = new HashMap<>();

        // Firestore resolves this value using server time.
        timeData.put(
                "serverTime",
                FieldValue.serverTimestamp()
        );

        timeReference.set(timeData)

                .addOnSuccessListener(unused -> {

                    if (!uid.equals(getCurrentUid())) {

                        callback.onFailure(
                                "Your authentication session has changed."
                        );

                        return;
                    }

                    // Retrieve the committed timestamp directly
                    // from the server, not from the local cache.
                    timeReference.get(Source.SERVER)

                            .addOnSuccessListener(document -> {

                                if (!uid.equals(getCurrentUid())) {

                                    callback.onFailure(
                                            "Your authentication session has changed."
                                    );

                                    return;
                                }

                                try {

                                    Timestamp timestamp =
                                            document.getTimestamp(
                                                    "serverTime"
                                            );

                                    if (!document.exists()
                                            || document.getMetadata()
                                            .hasPendingWrites()
                                            || timestamp == null) {

                                        throw new IllegalArgumentException(
                                                "Server timestamp is unavailable."
                                        );
                                    }

                                    cacheTrustedTime(
                                            uid,
                                            toMillis(timestamp)
                                    );

                                    Log.d(
                                            TAG,
                                            "Trusted server time synchronized."
                                    );

                                    callback.onSuccess();

                                } catch (RuntimeException e) {

                                    Log.e(
                                            TAG,
                                            "Invalid server time response",
                                            e
                                    );

                                    callback.onFailure(
                                            "Unable to validate server time."
                                    );
                                }
                            })

                            .addOnFailureListener(e -> {

                                Log.e(
                                        TAG,
                                        "Unable to retrieve server time",
                                        e
                                );

                                callback.onFailure(
                                        "Unable to retrieve trusted server time."
                                );
                            });
                })

                .addOnFailureListener(e -> {

                    Log.e(
                            TAG,
                            "Server time synchronization failed",
                            e
                    );

                    callback.onFailure(
                            "Unable to synchronize trusted server time."
                    );
                });
    }

    // ========================================================
    // RESTRICTION SYNCHRONIZATION
    // ========================================================

    /**
     * Synchronizes reporting restrictions from Firestore.
     *
     * An existing trusted time reference is reused
     * when it remains valid during the current boot.
     *
     * A fresh reference is requested when necessary.
     *
     * @param callback Synchronization result listener.
     */
    public void synchronize(RateLimitCallback callback) {

        String uid = getCurrentUid();

        if (uid == null) {

            callback.onFailure(
                    "Your account could not be authenticated."
            );

            return;
        }

        // Avoid unnecessary server timestamp writes
        // when a valid trusted reference already exists.
        if (hasTrustedTime()) {

            synchronizeRestrictionDocument(
                    uid,
                    callback
            );

            return;
        }

        synchronizeTrustedTime(new RateLimitCallback() {

            @Override
            public void onSuccess() {

                if (!uid.equals(getCurrentUid())) {

                    callback.onFailure(
                            "Your authentication session has changed."
                    );

                    return;
                }

                synchronizeRestrictionDocument(
                        uid,
                        callback
                );
            }

            @Override
            public void onFailure(String message) {

                callback.onFailure(message);
            }
        });
    }

    /**
     * Forces a fresh trusted time synchronization
     * before retrieving reporting restrictions.
     *
     * Intended for authoritative cooldown expiration
     * verification and recovery from invalid time references.
     *
     * @param callback Synchronization result listener.
     */
    public void synchronizeFresh(
            RateLimitCallback callback) {

        String uid = getCurrentUid();

        if (uid == null) {

            callback.onFailure(
                    "Your account could not be authenticated."
            );

            return;
        }

        synchronizeTrustedTime(new RateLimitCallback() {

            @Override
            public void onSuccess() {

                if (!uid.equals(getCurrentUid())) {

                    callback.onFailure(
                            "Your authentication session has changed."
                    );

                    return;
                }

                synchronizeRestrictionDocument(
                        uid,
                        callback
                );
            }

            @Override
            public void onFailure(String message) {

                callback.onFailure(message);
            }
        });
    }

    /**
     * Retrieves the authoritative reporting restriction
     * document directly from Firestore.
     *
     * @param uid Firebase user UID.
     * @param callback Synchronization result listener.
     */
    private void synchronizeRestrictionDocument(
            String uid,
            RateLimitCallback callback) {

        getReference(uid)

                .get(Source.SERVER)

                .addOnSuccessListener(document -> {

                    if (!uid.equals(getCurrentUid())) {

                        callback.onFailure(
                                "Your authentication session has changed."
                        );

                        return;
                    }

                    try {

                        if (document.getMetadata()
                                .hasPendingWrites()) {

                            throw new IllegalStateException(
                                    "Restriction data contains pending writes."
                            );
                        }

                        cacheDocument(uid, document);

                        callback.onSuccess();

                    } catch (RuntimeException e) {

                        Log.e(
                                TAG,
                                "Invalid restriction information",
                                e
                        );

                        callback.onFailure(
                                "Unable to validate reporting restrictions."
                        );
                    }
                })

                .addOnFailureListener(e -> {

                    Log.e(
                            TAG,
                            "Restriction synchronization failed",
                            e
                    );

                    callback.onFailure(
                            "Unable to synchronize reporting restrictions."
                    );
                });
    }

    /**
     * Converts a Firestore timestamp to milliseconds.
     *
     * @param timestamp Firestore timestamp.
     * @return Timestamp in milliseconds.
     */
    private long toMillis(Timestamp timestamp) {

        return timestamp == null
                ? 0L
                : timestamp.toDate().getTime();
    }

    /**
     * Validates and caches authoritative restriction data.
     *
     * Ensures that the retrieved document is consistent
     * with the RCMS reporting restriction policy.
     *
     * @param uid Firebase user UID.
     * @param document Retrieved restriction document.
     */
    private void cacheDocument(
            String uid,
            DocumentSnapshot document) {

        // No document means the reporter has not
        // submitted a report under RCMS.
        if (!document.exists()) {

            updateCache(
                    uid,
                    0,
                    0,
                    0L,
                    0L,
                    ReportRateLimit.RECOVERY_PERIOD / 1000L
            );

            return;
        }

        Long level =
                document.getLong("restrictionLevel");

        Long reports =
                document.getLong("reportsUsed");

        Long cooldownSeconds =
                document.getLong("cooldownSeconds");

        String conductStatus =
                document.getString("conductStatus");

        Timestamp lastReportTimestamp =
                document.getTimestamp("lastReportAt");

        // Validate required restriction fields.
        if (level == null
                || level < 0
                || level > 4
                || reports == null
                || reports < 1
                || reports > 10
                || cooldownSeconds == null
                || cooldownSeconds < 0
                || cooldownSeconds > 86400
                || conductStatus == null
                || lastReportTimestamp == null) {

            throw new IllegalArgumentException(
                    "Invalid reporting restriction document."
            );
        }

        // Validate consistency with the RCMS policy.
        ConductStatus expectedStatus =
                ReportRateLimit.getStatus(
                        reports.intValue()
                );

        long expectedCooldown =
                ReportRateLimit.getCooldownMillis(
                        reports.intValue()
                ) / 1000L;

        if (level.intValue() != expectedStatus.getLevel()
                || !expectedStatus.name().equals(conductStatus)
                || cooldownSeconds != expectedCooldown) {

            throw new IllegalArgumentException(
                    "Inconsistent reporting restriction information."
            );
        }

        long lastReportAt =
                toMillis(lastReportTimestamp);

        updateCache(
                uid,
                level.intValue(),
                reports.intValue(),
                cooldownSeconds,
                lastReportAt,
                ReportRateLimit.readInactivityResetSeconds(reports.intValue(),
                        document.contains("inactivityResetSeconds"),
                        document.get("inactivityResetSeconds"))
        );
    }

    // ========================================================
    // LOCAL RESTRICTION CACHE
    // ========================================================

    /**
     * Updates the local reporting restriction cache.
     *
     * The expiration timestamp is derived from:
     *
     * lastReportAt + cooldownSeconds
     *
     * The supplied lastReportAt must originate from
     * Firestore or a valid trusted time reference.
     *
     * This method performs no Firestore writes.
     *
     * @param uid Firebase user UID.
     * @param restrictionLevel Current restriction level.
     * @param reportsUsed Successful report count.
     * @param cooldownSeconds Cooldown duration in seconds.
     * @param lastReportAt Last report timestamp.
     */
    public void updateCache(
            String uid,
            int restrictionLevel,
            int reportsUsed,
            long cooldownSeconds,
            long lastReportAt,
            long inactivityResetSeconds) {

        if (uid == null
                || !uid.equals(getCurrentUid())) {

            return;
        }

        long cooldownMillis =
                cooldownSeconds * 1000L;

        long lockedUntil =
                cooldownMillis > 0L
                        ? lastReportAt + cooldownMillis
                        : 0L;

        preferences.edit()
                .putLong(key(uid, "inactivityResetSeconds"), inactivityResetSeconds)

                .putInt(
                        key(uid, "restrictionLevel"),
                        restrictionLevel
                )

                .putInt(
                        key(uid, "reportsUsed"),
                        reportsUsed
                )

                .putLong(
                        key(uid, "cooldownSeconds"),
                        cooldownSeconds
                )

                .putLong(
                        key(uid, "lockedUntil"),
                        lockedUntil
                )

                .putLong(
                        key(uid, "lastReportAt"),
                        lastReportAt
                )

                .putBoolean(
                        key(uid, "initialized"),
                        true
                )

                // Remove obsolete wall-clock-based
                // countdown references.
                .remove(
                        key(uid, "remainingAtSync")
                )

                .remove(
                        key(uid, "elapsedAtSync")
                )

                .apply();
    }

    /**
     * Checks whether restriction information has
     * already been cached for the current account.
     *
     * @return True if cached restriction data exists.
     */
    public boolean hasCachedStatus() {

        String uid = getCurrentUid();

        return uid != null
                && preferences.getBoolean(
                key(uid, "initialized"),
                false
        )
                && preferences.contains(
                key(uid, "cooldownSeconds")
        );
    }

    /**
     * Returns the cached restriction level.
     *
     * @return Restriction level from zero to four.
     */
    public int getRestrictionLevel() {

        String uid = getCurrentUid();

        if (uid == null) {
            return 0;
        }

        return preferences.getInt(
                key(uid, "restrictionLevel"),
                0
        );
    }

    /**
     * Returns the successful report count.
     *
     * @return Number of reports in the current cycle.
     */
    public int getReportsUsed() {

        String uid = getCurrentUid();

        if (uid == null || isRecoveryEligible()) {
            return 0;
        }

        return preferences.getInt(
                key(uid, "reportsUsed"),
                0
        );
    }

    /**
     * Returns the cached cooldown duration.
     *
     * @return Cooldown duration in seconds.
     */
    public long getCooldownSeconds() {

        String uid = getCurrentUid();

        if (uid == null) {
            return 0L;
        }

        return preferences.getLong(
                key(uid, "cooldownSeconds"),
                0L
        );
    }

    /**
     * Returns the authoritative or provisionally
     * derived restriction expiration timestamp.
     *
     * @return Expiration timestamp in milliseconds.
     */
    public long getLockedUntil() {

        String uid = getCurrentUid();

        if (uid == null) {
            return 0L;
        }

        return preferences.getLong(
                key(uid, "lockedUntil"),
                0L
        );
    }

    /**
     * Returns the timestamp of the last successful report.
     *
     * @return Last report timestamp in milliseconds.
     */
    public long getLastReportAt() {

        String uid = getCurrentUid();

        if (uid == null) {
            return 0L;
        }

        return preferences.getLong(
                key(uid, "lastReportAt"),
                0L
        );
    }

    // ========================================================
    // COOLDOWN VALIDATION
    // ========================================================

    /**
     * Determines whether reporting access requires
     * synchronization with Firestore.
     *
     * Missing restriction data or an invalid trusted
     * time reference must not authorize reporting.
     *
     * @return True if synchronization is required.
     */
    public boolean requiresSynchronization() {

        return !hasCachedStatus()
                || !hasTrustedTime();
    }

    /**
     * Calculates the remaining cooldown using
     * the trusted server time reference.
     *
     * Manual device clock changes do not affect
     * this calculation.
     *
     * If trusted time becomes unavailable, a cached
     * restriction is conservatively preserved until
     * synchronization can verify its expiration.
     *
     * @return Remaining cooldown in milliseconds.
     */
    public long getRemainingCooldownMillis() {

        if (!hasCachedStatus()) {
            return 0L;
        }

        long cooldownMillis =
                getCooldownSeconds() * 1000L;

        if (cooldownMillis <= 0L) {
            return 0L;
        }

        long trustedNow =
                getTrustedCurrentTimeMillis();

        // Never fall back to the device wall clock.
        //
        // After a reboot, preserve the restriction
        // until trusted time can be synchronized.
        if (trustedNow == INVALID_TIME) {

            return cooldownMillis;
        }

        long remaining =
                getLockedUntil() - trustedNow;

        return Math.min(
                cooldownMillis,
                Math.max(0L, remaining)
        );
    }

    /**
     * Checks whether a cached cooldown is active.
     *
     * No Firestore operation is performed.
     *
     * @return True if reporting remains restricted.
     */
    public boolean isCooldownActive() {

        return getRemainingCooldownMillis() > 0L;
    }

    /**
     * Checks whether the reporter is currently
     * serving the full 24-hour suspension.
     *
     * @return True if the full suspension is active.
     */
    public boolean isFullySuspended() {

        return ReportRateLimit.isFullySuspended(
                getReportsUsed()
        ) && isCooldownActive();
    }

    /**
     * Performs preliminary local submission validation.
     *
     * Reporting requires an authenticated account,
     * cached restriction information, a valid trusted
     * time reference, and no active cooldown.
     *
     * Firestore must still validate every submission.
     *
     * @return True if local reporting access is allowed.
     */
    public boolean canSubmitReport() {

        return getCurrentUid() != null
                && !requiresSynchronization()
                && !isCooldownActive();
    }

    /**
     * Checks potential eligibility for reporting
     * cycle recovery using trusted server time.
     *
     * Firestore independently validates the actual reset.
     *
     * @return True if the recovery period has elapsed.
     */
    public boolean isRecoveryEligible() {

        long lastReportAt =
                getLastReportAt();

        long trustedNow =
                getTrustedCurrentTimeMillis();

        if (lastReportAt <= 0L
                || trustedNow == INVALID_TIME
                || isCooldownActive()) {

            return false;
        }

        String uid = getCurrentUid();
        return uid != null && ReportRateLimit.hasInactivityExpired(trustedNow, lastReportAt,
                preferences.getLong(key(uid, "inactivityResetSeconds"),
                        ReportRateLimit.RECOVERY_PERIOD / 1000L));
    }
}