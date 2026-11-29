package com.safesasti.app.ui;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/**
 * Manages reusable timing operations for verification interfaces.
 *
 * Ensures loading dialogs remain visible for a minimum duration
 * and schedules delayed actions following verification results.
 *
 * Prevents scheduled UI operations from executing when the
 * associated activity is finishing or has been destroyed.
 */
public class VerificationTimingController {

    // Minimum duration of the verification loading state.
    private static final long MINIMUM_LOADING_TIME = 800L;

    // Duration of the verification failure state.
    private static final long FAILURE_DISPLAY_TIME = 1500L;

    // Duration of the verification success state.
    private static final long SUCCESS_DISPLAY_TIME = 800L;

    // Activity associated with the scheduled UI operations.
    private final Activity activity;

    // Handler responsible for scheduling actions on the main thread.
    private final Handler handler =
            new Handler(Looper.getMainLooper());

    // Prevents new actions from being scheduled after release.
    private boolean released = false;

    /**
     * Initializes the verification timing controller.
     *
     * @param activity Activity associated with the verification workflow.
     */
    public VerificationTimingController(Activity activity) {

        this.activity = activity;
    }

    /**
     * Records the starting time of a verification operation.
     *
     * Uses a monotonic clock to avoid interference from changes
     * to the device's system date or time.
     *
     * @return Current elapsed real time in milliseconds.
     */
    public long recordStartTime() {

        return SystemClock.elapsedRealtime();
    }

    /**
     * Executes an action after the minimum loading duration
     * has elapsed.
     *
     * If the verification operation has already exceeded the
     * minimum duration, no additional delay is introduced.
     *
     * @param startTime Starting time of the verification operation.
     * @param action Action to execute after the remaining delay.
     */
    public void runAfterMinimumLoading(
            long startTime,
            Runnable action
    ) {

        long elapsed = SystemClock.elapsedRealtime() - startTime;

        long remaining = Math.max(
                0,
                MINIMUM_LOADING_TIME - elapsed
        );

        scheduleAction(remaining, action);
    }

    /**
     * Executes an action after the configured failure
     * display duration.
     *
     * Typically used to dismiss a failure dialog and restore
     * the availability of verification controls.
     *
     * @param action Action to execute after the failure delay.
     */
    public void runAfterFailureDisplay(Runnable action) {

        scheduleAction(FAILURE_DISPLAY_TIME, action);
    }

    /**
     * Executes an action after the configured success
     * display duration.
     *
     * Typically used to dismiss a success dialog and navigate
     * to the next activity.
     *
     * @param action Action to execute after the success delay.
     */
    public void runAfterSuccessDisplay(Runnable action) {

        scheduleAction(SUCCESS_DISPLAY_TIME, action);
    }

    /**
     * Schedules an action on the main thread after
     * the specified delay.
     *
     * Checks the activity lifecycle before scheduling
     * and again before executing the action.
     *
     * @param delayMillis Delay before execution in milliseconds.
     * @param action Action to execute.
     */
    private void scheduleAction(
            long delayMillis,
            Runnable action
    ) {

        if (!canExecute()) return;

        handler.postDelayed(() -> {

            if (!canExecute()) return;

            action.run();

        }, delayMillis);
    }

    /**
     * Determines whether verification-related UI operations
     * can safely execute.
     *
     * @return True if the controller has not been released
     *         and the activity remains available.
     */
    private boolean canExecute() {

        return !released
                && !activity.isFinishing()
                && !activity.isDestroyed();
    }

    /**
     * Releases the timing controller and removes all
     * pending scheduled actions.
     *
     * Must be called when the associated activity is destroyed.
     * A released controller cannot schedule additional actions.
     */
    public void release() {

        released = true;

        handler.removeCallbacksAndMessages(null);
    }
}
