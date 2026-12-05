package com.safesasti.app.ui;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import com.safesasti.app.data.ReportRateLimitRepository;
import com.safesasti.app.model.ConductStatus;

import java.util.Locale;

/**
 * Manages client-side reporting restrictions for the
 * Reporter Conduct Management System (RCMS).
 *
 * <p>Coordinates trusted server time, locally cached
 * reporting restrictions, Firestore synchronization,
 * cooldown countdowns, and reporting access validation.
 *
 * <p>Cooldown calculations use trusted server time
 * combined with Android's monotonic clock rather than
 * the device's manually adjustable wall clock.
 *
 * <p>Firestore usage is optimized by reusing valid
 * trusted-time references whenever fresh server time
 * is not required.
 *
 * <p>Synchronization failures are subject to a minimum
 * retry interval to prevent excessive Firestore requests
 * during unstable network conditions.
 *
 * <p>Firestore Security Rules remain responsible for
 * authoritative reporting restriction enforcement.
 *
 * <p>Reporting restrictions do not disable the
 * Rescue Beacon or incoming notifications.
 */
public class ReportRateLimitController {

    // Logging identifier for RCMS operations.
    private static final String TAG = "RCMS";

    // Interval between local countdown updates.
    private static final long COUNTDOWN_INTERVAL_MS = 1000L;

    // Minimum delay following unsuccessful synchronization.
    private static final long SYNC_RETRY_INTERVAL_MS = 30000L;

    // Indicates that an accurate countdown is unavailable.
    private static final long UNKNOWN_REMAINING_TIME = -1L;

    // Repository responsible for trusted time and restriction data.
    private final ReportRateLimitRepository repository;

    // Listener responsible for restriction-related UI events.
    private final Listener listener;

    // Executes controller operations on the main UI thread.
    private final Handler handler =
            new Handler(Looper.getMainLooper());

    // Tracks whether the local countdown is running.
    private boolean countdownRunning = false;

    // Prevents overlapping synchronization requests
    // within this controller instance.
    private boolean synchronizing = false;

    // Prevents callbacks after the controller is released.
    private boolean released = false;

    // Indicates whether reporting access requires verification.
    private boolean awaitingVerification = false;

    // Retains suspension classification during verification.
    private boolean pendingSuspension = false;

    // Tracks whether initial synchronization has succeeded.
    private boolean initialSynchronizationComplete = false;

    // Indicates that fresh trusted server time is required
    // before reporting access can be restored.
    private boolean freshTimeRequired = false;

    // Tracks whether the current cooldown was verified.
    private long verifiedExpiration = -1L;

    // Earliest monotonic timestamp at which another
    // synchronization attempt may be initiated.
    //
    // This value is unaffected by manual changes
    // to the device's date and time.
    private long nextSynchronizationAllowedAt = 0L;

    // Executes the next scheduled countdown update.
    private final Runnable countdownRunnable =
            this::updateCountdown;

    // Retries unsuccessful synchronization after
    // the minimum retry interval has elapsed.
    private final Runnable synchronizationRetryRunnable =
            this::synchronize;

    /**
     * Defines callbacks for reporting restriction events.
     *
     * <p>Allows the activity to respond to restriction
     * changes without coupling the controller to
     * specific UI components.
     */
    public interface Listener {

        /**
         * Called when locally cached conduct information changes.
         *
         * @param status Current reporter conduct status.
         * @param reportsUsed Number of reports in the current cycle.
         */
        void onStatusChanged(
                ConductStatus status,
                int reportsUsed
        );

        /**
         * Called when reporting access is temporarily unavailable.
         *
         * @param status Current reporter conduct status.
         * @param remainingMillis Remaining restriction duration,
         *                        or -1 when verification is required.
         * @param fullySuspended True when a full suspension is active.
         */
        void onReportingBlocked(
                ConductStatus status,
                long remainingMillis,
                boolean fullySuspended
        );

        /**
         * Called whenever the local countdown updates.
         *
         * @param remainingMillis Remaining duration in milliseconds.
         * @param formattedTime Formatted countdown or verification text.
         */
        void onCountdownUpdated(
                long remainingMillis,
                String formattedTime
        );

        /**
         * Called when reporting access becomes available
         * following successful synchronization.
         */
        void onReportingUnlocked();

        /**
         * Called when restriction synchronization fails.
         *
         * @param message Description of the synchronization failure.
         */
        void onSynchronizationFailed(String message);
    }

    /**
     * Initializes the reporting restriction controller.
     *
     * @param context Application or activity context.
     * @param listener Listener receiving restriction-related events.
     */
    public ReportRateLimitController(
            Context context,
            Listener listener
    ) {

        this.repository =
                new ReportRateLimitRepository(
                        context.getApplicationContext()
                );

        this.listener = listener;
    }

    // ========================================================
    // INITIALIZATION
    // ========================================================

    /**
     * Initializes reporting restriction management.
     *
     * <p>Restores locally cached restrictions immediately
     * while retrieving the current authoritative state
     * from Firestore.
     *
     * <p>An existing trusted-time reference may be reused
     * when it remains valid during the current device boot.
     *
     * <p>Fresh server time is required when trusted time
     * is unavailable or an expired cooldown has not yet
     * received authoritative verification.
     *
     * <p>Reporting remains unavailable until initial
     * synchronization and any required expiration
     * verification have completed successfully.
     */
    public void initialize() {

        if (released) {
            return;
        }

        initialSynchronizationComplete = false;

        awaitingVerification = true;

        pendingSuspension =
                repository.getReportsUsed() >= 10;

        // Reset the controller's expiration verification state.
        verifiedExpiration = -1L;

        // Request fresh time only when the existing
        // trusted-time reference cannot be reused.
        freshTimeRequired =
                !repository.hasTrustedTime();

        // An already expired cached restriction must
        // still receive fresh server-time verification.
        if (requiresExpirationVerification()) {

            freshTimeRequired = true;
        }

        refreshLocalState();

        synchronize();
    }

    // ========================================================
    // FIRESTORE SYNCHRONIZATION
    // ========================================================

    /**
     * Synchronizes the reporter's restriction information.
     *
     * <p>Distinguishes between restriction verification
     * and trusted-time verification.
     *
     * <p>Initial restriction synchronization does not
     * automatically require a new server timestamp when
     * an existing trusted-time reference remains valid.
     *
     * <p>Fresh server time is requested when the reference
     * becomes unavailable or expiration verification
     * explicitly requires it.
     *
     * <p>All synchronization requests are subject to
     * overlapping-request and retry-interval protection.
     */
    public void synchronize() {

        if (released || synchronizing) {
            return;
        }

        boolean requiresFreshTime =
                freshTimeRequired
                        || !repository.hasTrustedTime()
                        || requiresExpirationVerification();

        synchronizeInternal(requiresFreshTime);
    }

    /**
     * Determines whether synchronization is temporarily
     * delayed following a previous failure.
     *
     * <p>Uses Android's monotonic clock so changing the
     * device's date or time cannot bypass the retry interval.
     *
     * <p>This method performs no Firestore operations.
     *
     * @return Remaining retry delay in milliseconds.
     */
    private long getRemainingRetryDelayMillis() {

        return Math.max(
                0L,
                nextSynchronizationAllowedAt
                        - SystemClock.elapsedRealtime()
        );
    }

    /**
     * Performs restriction synchronization using the
     * appropriate trusted-time synchronization method.
     *
     * <p>Normal synchronization reuses an existing
     * trusted-time reference whenever possible.
     *
     * <p>Fresh synchronization obtains a new authoritative
     * timestamp before retrieving restriction information.
     *
     * <p>Requests initiated during the retry interval
     * are deferred rather than sent immediately.
     *
     * @param freshTime True to request a fresh server timestamp.
     */
    private void synchronizeInternal(boolean freshTime) {

        if (released) {
            return;
        }

        // Preserve fresh-time requirements even when
        // synchronization is temporarily unavailable.
        if (freshTime) {

            freshTimeRequired = true;
        }

        // Prevent overlapping requests from this controller.
        if (synchronizing) {
            return;
        }

        // Enforce the retry interval across every
        // synchronization entry point.
        if (getRemainingRetryDelayMillis() > 0L) {

            scheduleSynchronizationRetry();

            return;
        }

        // Determine the actual synchronization method.
        //
        // Recheck trusted time because its availability
        // may have changed since the original request.
        final boolean useFreshTime =
                freshTimeRequired
                        || !repository.hasTrustedTime();

        synchronizing = true;

        // Remove pending retries before starting a new request.
        handler.removeCallbacks(
                synchronizationRetryRunnable
        );

        // Diagnostic logging allows synchronization
        // behavior to be verified through Logcat.
        Log.d(
                TAG,
                useFreshTime
                        ? "Starting fresh restriction synchronization."
                        : "Starting restriction synchronization using cached trusted time."
        );

        ReportRateLimitRepository.RateLimitCallback callback =
                new ReportRateLimitRepository.RateLimitCallback() {

                    /**
                     * Handles successful synchronization.
                     *
                     * <p>Normal synchronization must not
                     * authorize reporting when the retrieved
                     * restriction requires fresh expiration
                     * verification.
                     */
                    @Override
                    public void onSuccess() {

                        if (released) {
                            return;
                        }

                        synchronizing = false;

                        // A successful response must still provide
                        // a usable trusted-time reference.
                        if (repository.requiresSynchronization()) {

                            freshTimeRequired = true;

                            handleSynchronizationFailure(
                                    "Trusted server time is unavailable."
                            );

                            return;
                        }

                        // Clear the retry interval after a
                        // successfully completed synchronization.
                        nextSynchronizationAllowedAt = 0L;

                        handler.removeCallbacks(
                                synchronizationRetryRunnable
                        );

                        // Normal synchronization may discover
                        // an expired restriction that was not
                        // present in the original local cache.
                        //
                        // Never mark that expiration as verified
                        // using only an older trusted-time reference.
                        if (!useFreshTime
                                && (freshTimeRequired
                                || requiresExpirationVerification())) {

                            awaitingVerification = true;

                            freshTimeRequired = true;

                            pendingSuspension =
                                    repository.getReportsUsed() >= 10;

                            stopCountdown();

                            notifyStatusChanged();

                            notifyReportingBlocked();

                            notifyCountdownState();

                            Log.d(
                                    TAG,
                                    "Fresh expiration verification required."
                            );

                            // Retrieve fresh trusted time before
                            // allowing reporting access.
                            synchronizeInternal(true);

                            return;
                        }

                        boolean wasAwaitingVerification =
                                awaitingVerification;

                        initialSynchronizationComplete = true;

                        awaitingVerification = false;

                        pendingSuspension = false;

                        freshTimeRequired = false;

                        // Record the expiration timestamp that
                        // has already received verification.
                        //
                        // Only fresh synchronization may verify
                        // a newly discovered expired restriction.
                        if (!repository.isCooldownActive()) {

                            if (useFreshTime) {

                                verifiedExpiration =
                                        repository.getLockedUntil();
                            }

                        } else {

                            // An active restriction must receive
                            // verification when its countdown expires.
                            verifiedExpiration = -1L;
                        }

                        Log.d(
                                TAG,
                                "Reporting restrictions synchronized."
                        );

                        // Restart countdown management using
                        // the newly synchronized restriction.
                        stopCountdown();

                        refreshLocalState();

                        // Notify the activity only when reporting
                        // access is actually available.
                        if (wasAwaitingVerification
                                && !isReportingRestricted()) {

                            listener.onReportingUnlocked();
                        }
                    }

                    /**
                     * Handles unsuccessful synchronization.
                     *
                     * @param message Synchronization error description.
                     */
                    @Override
                    public void onFailure(String message) {

                        handleSynchronizationFailure(message);
                    }
                };

        // Request fresh authoritative time only when
        // required by the current verification state.
        if (useFreshTime) {

            repository.synchronizeFresh(callback);

        } else {

            repository.synchronize(callback);
        }
    }

    /**
     * Handles unsuccessful restriction synchronization.
     *
     * <p>Preserves existing reporting restrictions and
     * establishes a minimum retry interval before another
     * synchronization request may be initiated.
     *
     * <p>The retry interval is enforced even when the
     * activity resumes or reporting access is requested.
     *
     * <p>Does not repeatedly query Firestore every second.
     *
     * @param message Synchronization error description.
     */
    private void handleSynchronizationFailure(
            String message
    ) {

        if (released) {
            return;
        }

        synchronizing = false;

        // Establish the earliest permitted retry time.
        //
        // Monotonic time prevents device clock changes
        // from shortening the retry interval.
        nextSynchronizationAllowedAt =
                SystemClock.elapsedRealtime()
                        + SYNC_RETRY_INTERVAL_MS;

        Log.w(
                TAG,
                "Restriction synchronization failed: "
                        + message
        );

        // Preserve the restriction when authoritative
        // verification has not yet been completed.
        if (!initialSynchronizationComplete
                || repository.requiresSynchronization()
                || awaitingVerification
                || freshTimeRequired
                || requiresExpirationVerification()) {

            awaitingVerification = true;

            pendingSuspension =
                    repository.getReportsUsed() >= 10;

            // Require fresh trusted time when the
            // existing reference is no longer valid.
            if (!repository.hasTrustedTime()) {

                freshTimeRequired = true;

                stopCountdown();
            }

            notifyReportingBlocked();

            notifyCountdownState();

            scheduleSynchronizationRetry();
        }

        listener.onSynchronizationFailed(message);
    }

    /**
     * Schedules synchronization after the remaining
     * retry interval has elapsed.
     *
     * <p>Repeated requests do not restart the entire
     * 30-second retry interval.
     *
     * <p>The original retry deadline is preserved so
     * reporting access is not unnecessarily delayed.
     *
     * <p>Only one retry callback is retained at a time.
     */
    private void scheduleSynchronizationRetry() {

        if (released || synchronizing) {
            return;
        }

        handler.removeCallbacks(
                synchronizationRetryRunnable
        );

        long remainingDelay =
                getRemainingRetryDelayMillis();

        Log.d(
                TAG,
                "Synchronization retry scheduled in "
                        + remainingDelay
                        + " ms."
        );

        handler.postDelayed(
                synchronizationRetryRunnable,
                remainingDelay
        );
    }

    // ========================================================
    // LOCAL RESTRICTION STATE
    // ========================================================

    /**
     * Refreshes reporting restrictions using the local cache.
     *
     * <p>Starts the countdown when a valid trusted-time
     * reference and an active cooldown are available.
     *
     * <p>Preserves restrictions when trusted time is
     * unavailable or expiration verification is pending.
     *
     * <p>Ordinary local state refreshes do not initiate
     * unnecessary Firestore operations.
     */
    public void refreshLocalState() {

        if (released) {
            return;
        }

        // Missing trusted time must never be interpreted
        // as an expired reporting restriction.
        if (repository.requiresSynchronization()) {

            awaitingVerification = true;

            pendingSuspension =
                    repository.getReportsUsed() >= 10;

            // Missing restriction data alone does not
            // require a new server timestamp.
            if (!repository.hasTrustedTime()) {

                freshTimeRequired = true;
            }

            stopCountdown();

            notifyStatusChanged();

            notifyReportingBlocked();

            notifyCountdownState();

            // Initialization, access attempts, and
            // scheduled retries handle synchronization.
            return;
        }

        // Resume an active countdown using trusted time.
        if (repository.isCooldownActive()) {

            verifiedExpiration = -1L;

            notifyStatusChanged();

            startCountdown();

            return;
        }

        stopCountdown();

        // A locally expired cooldown must be verified
        // before restoring reporting access.
        if (requiresExpirationVerification()) {

            beginExpirationVerification();

            return;
        }

        notifyStatusChanged();

        // Initial synchronization or fresh verification
        // may still be pending.
        if (awaitingVerification
                || freshTimeRequired
                || !initialSynchronizationComplete) {

            notifyReportingBlocked();

            notifyCountdownState();
        }
    }

    /**
     * Determines whether a locally expired cooldown
     * still requires authoritative verification.
     *
     * <p>Previously verified expiration timestamps
     * do not trigger repeated synchronization requests.
     *
     * <p>This method performs no Firestore operations.
     *
     * @return True when expiration has not been verified.
     */
    private boolean requiresExpirationVerification() {

        if (repository.requiresSynchronization()
                || repository.isCooldownActive()) {

            return false;
        }

        long expiration =
                repository.getLockedUntil();

        return repository.getCooldownSeconds() > 0L
                && expiration > 0L
                && expiration != verifiedExpiration;
    }

    /**
     * Begins authoritative cooldown expiration verification.
     *
     * <p>Preserves the reporting restriction until fresh
     * trusted server time and the restriction document
     * have been retrieved successfully.
     *
     * <p>Fresh-time requirements remain pending when
     * another synchronization is already in progress.
     *
     * <p>All requests pass through the centralized
     * synchronization retry protection.
     */
    private void beginExpirationVerification() {

        if (released) {
            return;
        }

        awaitingVerification = true;

        freshTimeRequired = true;

        pendingSuspension =
                repository.getReportsUsed() >= 10;

        stopCountdown();

        notifyReportingBlocked();

        notifyCountdownState();

        // The synchronization method handles both
        // overlapping requests and retry restrictions.
        synchronizeInternal(true);
    }

    // ========================================================
    // REPORTING ACCESS VALIDATION
    // ========================================================

    /**
     * Validates whether the reporter may enter
     * the emergency reporting interface.
     *
     * @return True when local reporting access is available.
     */
    public boolean canOpenReportingForm() {

        return validateReportingAccess();
    }

    /**
     * Revalidates reporting access immediately before
     * submitting an emergency report.
     *
     * @return True when local submission access is available.
     */
    public boolean canSubmitReport() {

        return validateReportingAccess();
    }

    /**
     * Validates the reporter's locally cached privileges.
     *
     * <p>Requires initialized restriction information,
     * valid trusted time, no active cooldown, and
     * completed expiration verification.
     *
     * <p>Active restrictions are rejected locally without
     * performing unnecessary Firestore operations.
     *
     * <p>Repeated access attempts cannot bypass the
     * synchronization retry interval.
     *
     * <p>Firestore independently validates every
     * report submission.
     *
     * @return True when local reporting access is available.
     */
    private boolean validateReportingAccess() {

        if (released) {
            return false;
        }

        // Trusted time and restriction information
        // must be available before reporting is authorized.
        if (repository.requiresSynchronization()) {

            awaitingVerification = true;

            pendingSuspension =
                    repository.getReportsUsed() >= 10;

            if (!repository.hasTrustedTime()) {

                freshTimeRequired = true;
            }

            stopCountdown();

            notifyReportingBlocked();

            notifyCountdownState();

            synchronize();

            return false;
        }

        // Reject active restrictions locally without
        // performing unnecessary Firestore operations.
        if (repository.isCooldownActive()) {

            notifyReportingBlocked();

            startCountdown();

            return false;
        }

        // Verify locally expired restrictions.
        if (requiresExpirationVerification()) {

            beginExpirationVerification();

            return false;
        }

        // Prevent reporting while initial synchronization
        // or required verification remains incomplete.
        if (!initialSynchronizationComplete
                || awaitingVerification
                || freshTimeRequired) {

            notifyReportingBlocked();

            synchronize();

            return false;
        }

        // Perform the repository's final local validation.
        return repository.canSubmitReport();
    }

    // ========================================================
    // LOCAL COOLDOWN COUNTDOWN
    // ========================================================

    /**
     * Starts the local reporting restriction countdown.
     *
     * <p>Prevents duplicate countdown callbacks and
     * avoids displaying an inaccurate countdown when
     * trusted server time is unavailable.
     *
     * <p>Countdown updates are calculated locally and
     * do not consume Firestore reads or writes.
     */
    private void startCountdown() {

        if (released || countdownRunning) {
            return;
        }

        if (!repository.hasTrustedTime()) {

            awaitingVerification = true;

            freshTimeRequired = true;

            notifyCountdownState();

            return;
        }

        countdownRunning = true;

        handler.removeCallbacks(countdownRunnable);

        updateCountdown();
    }

    /**
     * Updates the remaining reporting restriction duration.
     *
     * <p>Uses the repository's trusted-time estimate.
     *
     * <p>No Firestore operations are performed during
     * ordinary countdown updates.
     *
     * <p>Fresh synchronization is requested when the
     * cooldown reaches zero.
     */
    private void updateCountdown() {

        if (released || !countdownRunning) {
            return;
        }

        handler.removeCallbacks(countdownRunnable);

        // Stop the countdown if the trusted-time
        // reference becomes unavailable.
        if (repository.requiresSynchronization()) {

            awaitingVerification = true;

            pendingSuspension =
                    repository.getReportsUsed() >= 10;

            if (!repository.hasTrustedTime()) {

                freshTimeRequired = true;
            }

            stopCountdown();

            notifyReportingBlocked();

            notifyCountdownState();

            synchronize();

            return;
        }

        long remainingMillis =
                repository.getRemainingCooldownMillis();

        // Reaching zero does not immediately authorize
        // reporting. Verify expiration first.
        if (remainingMillis <= 0L) {

            beginExpirationVerification();

            return;
        }

        // Notify the activity of the current countdown.
        listener.onCountdownUpdated(
                remainingMillis,
                formatRemainingTime(remainingMillis)
        );

        // Schedule the next local countdown update.
        handler.postDelayed(
                countdownRunnable,
                Math.min(
                        COUNTDOWN_INTERVAL_MS,
                        remainingMillis
                )
        );
    }

    /**
     * Stops the local restriction countdown and removes
     * pending countdown callbacks.
     */
    private void stopCountdown() {

        countdownRunning = false;

        handler.removeCallbacks(countdownRunnable);
    }

    // ========================================================
    // UI NOTIFICATIONS
    // ========================================================

    /**
     * Notifies the activity of the current locally
     * cached reporter conduct status.
     */
    private void notifyStatusChanged() {

        if (released || !repository.hasCachedStatus()) {
            return;
        }

        listener.onStatusChanged(
                repository.getConductStatus(),
                repository.getReportsUsed()
        );
    }

    /**
     * Notifies the activity that reporting access
     * is temporarily unavailable.
     */
    private void notifyReportingBlocked() {

        if (released) {
            return;
        }

        listener.onReportingBlocked(
                repository.getConductStatus(),
                getRemainingCooldownMillis(),
                isFullySuspended()
        );
    }

    /**
     * Notifies the activity of the current countdown
     * or trusted-time verification state.
     */
    private void notifyCountdownState() {

        if (released) {
            return;
        }

        long remainingMillis =
                getRemainingCooldownMillis();

        listener.onCountdownUpdated(
                remainingMillis,
                formatRemainingTime(remainingMillis)
        );
    }

    // ========================================================
    // RESTRICTION STATE GETTERS
    // ========================================================

    /**
     * Determines whether reporting functionality
     * is currently restricted.
     *
     * <p>Reporting remains unavailable when trusted time
     * is missing, initialization is incomplete, an active
     * cooldown exists, or verification remains pending.
     *
     * @return True when reporting access is unavailable.
     */
    public boolean isReportingRestricted() {

        return !initialSynchronizationComplete
                || repository.requiresSynchronization()
                || repository.isCooldownActive()
                || awaitingVerification
                || freshTimeRequired
                || requiresExpirationVerification();
    }

    /**
     * Determines whether the reporter is serving
     * the full 24-hour reporting suspension.
     *
     * @return True when full suspension is active
     *         or awaiting verification.
     */
    public boolean isFullySuspended() {

        return repository.isFullySuspended()
                || (awaitingVerification && pendingSuspension)
                || (repository.getReportsUsed() >= 10
                && requiresExpirationVerification());
    }

    /**
     * Determines whether trusted server time is available.
     *
     * @return True when a valid trusted-time reference exists.
     */
    public boolean hasTrustedTime() {

        return repository.hasTrustedTime();
    }

    /**
     * Retrieves the reporter's current conduct status.
     *
     * @return Current locally cached conduct status.
     */
    public ConductStatus getConductStatus() {

        return repository.getConductStatus();
    }

    /**
     * Retrieves the number of accepted reports
     * during the current reporting cycle.
     *
     * @return Number of accepted reports.
     */
    public int getReportsUsed() {

        return repository.getReportsUsed();
    }

    /**
     * Retrieves the remaining reporting restriction duration.
     *
     * <p>Returns an unknown duration when trusted time
     * is unavailable or expiration requires verification.
     *
     * @return Remaining milliseconds or -1 when verification
     *         is required.
     */
    public long getRemainingCooldownMillis() {

        if (repository.requiresSynchronization()) {

            return UNKNOWN_REMAINING_TIME;
        }

        long remainingMillis =
                repository.getRemainingCooldownMillis();

        // A valid active countdown may still be displayed
        // while synchronization is in progress.
        if (remainingMillis > 0L) {

            return remainingMillis;
        }

        // Do not display zero while reporting access
        // is still awaiting authoritative verification.
        if (awaitingVerification
                || freshTimeRequired
                || !initialSynchronizationComplete
                || requiresExpirationVerification()) {

            return UNKNOWN_REMAINING_TIME;
        }

        return 0L;
    }

    /**
     * Determines whether usable restriction information
     * is available for the current account.
     *
     * @return True when cached restriction information
     *         and trusted time are both available.
     */
    public boolean hasCachedStatus() {

        return repository.hasCachedStatus()
                && repository.hasTrustedTime();
    }

    /**
     * Determines whether restriction synchronization
     * is currently in progress.
     *
     * @return True when synchronization is active.
     */
    public boolean isSynchronizing() {

        return synchronizing;
    }

    /**
     * Determines whether reporting access is awaiting
     * authoritative server verification.
     *
     * @return True when verification is pending.
     */
    public boolean isAwaitingVerification() {

        return awaitingVerification
                || freshTimeRequired
                || !initialSynchronizationComplete
                || repository.requiresSynchronization()
                || requiresExpirationVerification();
    }

    // ========================================================
    // COUNTDOWN FORMATTING
    // ========================================================

    /**
     * Formats the remaining restriction duration as HH:MM:SS.
     *
     * <p>Rounds remaining milliseconds upward to prevent
     * displaying zero before the countdown actually expires.
     *
     * <p>Negative durations indicate that trusted time
     * or restriction expiration is being verified.
     *
     * @param remainingMillis Remaining duration in milliseconds.
     * @return Formatted countdown or verification message.
     */
    public static String formatRemainingTime(
            long remainingMillis
    ) {

        // Do not display an inaccurate countdown
        // while trusted time is unavailable.
        if (remainingMillis < 0L) {

            return "VERIFYING...";
        }

        long totalSeconds =
                (remainingMillis + 999L) / 1000L;

        long hours =
                totalSeconds / 3600L;

        long minutes =
                (totalSeconds % 3600L) / 60L;

        long seconds =
                totalSeconds % 60L;

        return String.format(
                Locale.US,
                "%02d:%02d:%02d",
                hours,
                minutes,
                seconds
        );
    }

    // ========================================================
    // RESOURCE CLEANUP
    // ========================================================

    /**
     * Releases controller-owned resources.
     *
     * <p>Stops countdown updates and synchronization retries.
     *
     * <p>Prevents pending asynchronous callbacks from
     * updating a destroyed activity.
     *
     * <p>Does not cancel outstanding Firestore operations,
     * remove cached restriction information, or modify
     * Firestore documents.
     */
    public void release() {

        released = true;

        stopCountdown();

        handler.removeCallbacks(
                synchronizationRetryRunnable
        );

        // Reset the controller-owned retry deadline.
        nextSynchronizationAllowedAt = 0L;
    }
}