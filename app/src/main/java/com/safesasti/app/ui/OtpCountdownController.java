package com.safesasti.app.ui;

import android.annotation.SuppressLint;
import android.os.CountDownTimer;
import android.os.SystemClock;
import android.widget.TextView;

import java.util.Locale;

/**
 * Manages OTP expiration and resend cooldown timing.
 *
 * Responsible for calculating verification deadlines,
 * managing the resend countdown, and updating the resend
 * button according to the remaining cooldown duration.
 *
 * Uses a monotonic clock to prevent device date and time
 * changes from affecting countdown calculations.
 */
public class OtpCountdownController {

    // Interval between countdown updates in milliseconds.
    private static final long COUNTDOWN_INTERVAL = 1000L;

    // TextView used as the resend OTP button.
    private final TextView btnResendOtp;

    // Deadline after which another OTP may be requested.
    private long resendDeadline;

    // Deadline after which the current OTP expires.
    private long expiryDeadline;

    // Tracks whether a verification operation is in progress.
    private boolean busy = false;

    // Timer responsible for updating the resend countdown.
    private CountDownTimer resendTimer;

    /**
     * Initializes the countdown controller.
     *
     * @param btnResendOtp TextView used to request a new OTP.
     */
    public OtpCountdownController(TextView btnResendOtp) {

        this.btnResendOtp = btnResendOtp;
    }

    /**
     * Calculates new verification deadlines using durations
     * returned by the OTP backend.
     *
     * Used when an OTP is initially requested or successfully resent.
     *
     * @param resendAfter Resend cooldown duration in seconds.
     * @param expiresIn OTP validity duration in seconds.
     */
    public void setDeadlines(int resendAfter, int expiresIn) {

        long now = SystemClock.elapsedRealtime();

        resendDeadline = now + resendAfter * 1000L;
        expiryDeadline = now + expiresIn * 1000L;
    }

    /**
     * Restores previously saved verification deadlines.
     *
     * Preserves the remaining cooldown and expiration durations
     * instead of restarting them after activity recreation.
     *
     * @param resendDeadline Previously saved resend deadline.
     * @param expiryDeadline Previously saved expiration deadline.
     */
    public void restoreDeadlines(
            long resendDeadline,
            long expiryDeadline
    ) {

        this.resendDeadline = resendDeadline;
        this.expiryDeadline = expiryDeadline;
    }

    /**
     * Retrieves the current resend deadline for state preservation.
     *
     * @return Resend deadline in elapsed real time milliseconds.
     */
    public long getResendDeadline() {

        return resendDeadline;
    }

    /**
     * Retrieves the current expiration deadline for state preservation.
     *
     * @return Expiration deadline in elapsed real time milliseconds.
     */
    public long getExpiryDeadline() {

        return expiryDeadline;
    }

    /**
     * Determines whether the current OTP has expired.
     *
     * @return True if the expiration deadline has been reached;
     *         otherwise, false.
     */
    public boolean isExpired() {

        return SystemClock.elapsedRealtime() >= expiryDeadline;
    }

    /**
     * Determines whether another OTP request is currently allowed
     * by the local cooldown and verification state.
     *
     * @return True if the cooldown has ended and no verification
     *         operation is in progress.
     */
    public boolean canResend() {

        return !busy
                && SystemClock.elapsedRealtime() >= resendDeadline;
    }

    /**
     * Calculates the remaining resend cooldown duration.
     *
     * Prevents negative countdown values after the deadline
     * has been reached.
     *
     * @return Remaining cooldown duration in milliseconds.
     */
    private long getRemainingResendTime() {

        return Math.max(
                0,
                resendDeadline - SystemClock.elapsedRealtime()
        );
    }

    /**
     * Starts or restarts the resend countdown timer.
     *
     * Cancels any existing timer to prevent overlapping countdowns
     * and immediately updates the resend button appearance.
     */
    public void startResendCountdown() {

        cancelCountdown();

        long remaining = getRemainingResendTime();

        updateResendButton();

        // No timer is required when the cooldown has already ended.
        if (remaining == 0) return;

        resendTimer = new CountDownTimer(
                remaining,
                COUNTDOWN_INTERVAL
        ) {

            /**
             * Updates the resend button during the countdown.
             *
             * @param millisUntilFinished Remaining timer duration.
             */
            @Override
            public void onTick(long millisUntilFinished) {

                updateResendButton();
            }

            /**
             * Restores the resend button when the cooldown ends,
             * provided no verification operation is in progress.
             */
            @Override
            public void onFinish() {

                resendTimer = null;

                updateResendButton();
            }

        }.start();
    }

    /**
     * Updates the verification busy state and refreshes
     * the availability of the resend button.
     *
     * Prevents resend requests while another verification
     * operation is in progress.
     *
     * @param busy Whether a verification operation is active.
     */
    public void setBusy(boolean busy) {

        this.busy = busy;

        updateResendButton();
    }

    /**
     * Updates the resend button according to the remaining
     * cooldown duration and current verification state.
     *
     * Displays the remaining duration in MM:SS format while
     * the cooldown is active.
     *
     * Enables the resend button only when the cooldown has
     * ended and no verification operation is in progress.
     */
    @SuppressLint("SetTextI18n")
    private void updateResendButton() {

        long remaining = getRemainingResendTime();

        if (remaining > 0) {

            // Round upward to avoid displaying zero prematurely.
            long seconds = (remaining + 999) / 1000;

            btnResendOtp.setText(
                    String.format(
                            Locale.getDefault(),
                            "Resend code in %02d:%02d",
                            seconds / 60,
                            seconds % 60
                    )
            );

            // Disable resend while the cooldown is active.
            btnResendOtp.setEnabled(false);
            btnResendOtp.setAlpha(0.5f);

        } else {

            btnResendOtp.setText("Resend code");

            // Resend remains unavailable during verification.
            btnResendOtp.setEnabled(!busy);
            btnResendOtp.setAlpha(busy ? 0.5f : 1f);
        }
    }

    /**
     * Cancels the active resend countdown timer.
     *
     * Does not modify the stored verification deadlines.
     */
    private void cancelCountdown() {

        if (resendTimer != null) {

            resendTimer.cancel();
            resendTimer = null;
        }
    }

    /**
     * Releases countdown resources associated with the activity.
     *
     * Must be called when the associated activity is destroyed
     * to prevent timer callbacks from updating an obsolete view.
     */
    public void release() {

        cancelCountdown();
    }
}
