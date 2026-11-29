package com.safesasti.app.ui;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.view.Window;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.safesasti.app.R;

/**
 * Manages reusable loading and verification dialogs throughout
 * the application.
 *
 * Supports standard verification loading, compact loading indicators,
 * delayed emergency submission warnings, and animated verification
 * success and failure indicators.
 *
 * Uses a custom XML layout to maintain a consistent user interface
 * across onboarding, authentication, and emergency reporting.
 */
public class VerificationDialogController {

    // Dialog and its associated UI components.
    private final Dialog dialog;
    private final ProgressBar progressBar;
    private final ImageView statusIcon;
    private final TextView title;
    private final TextView message;

    // Determines whether the dialog uses its compact presentation.
    private boolean compactMode = false;

    /**
     * Initializes the reusable verification dialog and binds
     * its custom XML layout components.
     *
     * Disables manual dismissal to prevent accidental interruption
     * of operations while loading feedback is displayed.
     *
     * @param context Activity context used to create the dialog.
     */
    public VerificationDialogController(Context context) {

        dialog = new Dialog(context);

        // Remove the default Android dialog title.
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        // Apply the custom dialog layout.
        dialog.setContentView(R.layout.dialog_verification);

        // Prevent dismissal through Back navigation or outside taps.
        dialog.setCancelable(false);

        progressBar = dialog.findViewById(
                R.id.progressVerification);

        statusIcon = dialog.findViewById(
                R.id.ivVerificationStatus);

        title = dialog.findViewById(
                R.id.tvVerificationTitle);

        message = dialog.findViewById(
                R.id.tvVerificationMessage);
    }

    /**
     * Displays the standard loading dialog during school
     * identification verification.
     *
     * Shows a progress indicator alongside a title and descriptive
     * message while verification is in progress.
     */
    @SuppressLint("SetTextI18n")
    public void showLoading() {

        compactMode = false;

        // Cancel any animation remaining from a previous dialog state.
        statusIcon.animate().cancel();

        // Display the loading indicator instead of a result icon.
        progressBar.setVisibility(View.VISIBLE);
        statusIcon.setVisibility(View.GONE);

        title.setVisibility(View.VISIBLE);
        message.setVisibility(View.VISIBLE);

        title.setText("Verifying your details");

        message.setText(
                "Please wait while we verify your school identification number."
        );

        showDialog(false);
    }

    /**
     * Displays a compact loading dialog containing only
     * a progress indicator.
     *
     * Used during OTP operations and emergency report submissions
     * where additional descriptive text is initially unnecessary.
     */
    public void showSpinnerOnly() {

        compactMode = true;

        statusIcon.animate().cancel();

        progressBar.setVisibility(View.VISIBLE);
        statusIcon.setVisibility(View.GONE);

        // Hide descriptive text to maintain the compact layout.
        title.setVisibility(View.GONE);
        message.setVisibility(View.GONE);

        showDialog(true);
    }

    /**
     * Displays an extended loading dialog when an emergency
     * report submission takes longer than expected.
     *
     * Informs the reporter that submission has not yet been
     * confirmed and provides alternative instructions for
     * obtaining immediate assistance.
     *
     * This method only updates the dialog's presentation.
     * It does not cancel, retry, or modify the pending submission.
     */
    @SuppressLint("SetTextI18n")
    public void showSubmissionDelayed() {

        // Expand the compact loading dialog to display the warning.
        compactMode = false;

        statusIcon.animate().cancel();

        progressBar.setVisibility(View.VISIBLE);
        statusIcon.setVisibility(View.GONE);

        title.setVisibility(View.VISIBLE);
        message.setVisibility(View.VISIBLE);

        title.setText("Submission delayed");

        message.setText(
                "Your emergency report has not yet been confirmed. "
                        + "Please check your internet connection.\n\n"
                        + "If you need immediate assistance, "
                        + "contact school personnel directly."
        );

        showDialog(false);
    }

    /**
     * Displays a successful verification result using
     * an animated success icon.
     *
     * Preserves the current compact or standard presentation.
     * Descriptive text remains hidden when compact mode is active.
     */
    @SuppressLint("SetTextI18n")
    public void showSuccess() {

        title.setText("Verification successful");

        message.setText(
                "Your school record has been successfully validated."
        );

        // Preserve text visibility according to the current dialog mode.
        title.setVisibility(
                compactMode ? View.GONE : View.VISIBLE
        );

        message.setVisibility(
                compactMode ? View.GONE : View.VISIBLE
        );

        // Replace the loading indicator with an animated success icon.
        showStatusIcon(R.drawable.ic_verification_success);

        showDialog(compactMode);
    }

    /**
     * Displays a failed verification result using an animated
     * failure icon and a descriptive error message.
     *
     * Uses the standard dialog width to ensure that the error
     * message remains visible and readable.
     *
     * @param errorMessage Description of the verification failure.
     */
    @SuppressLint("SetTextI18n")
    public void showFailure(String errorMessage) {

        title.setVisibility(View.VISIBLE);
        message.setVisibility(View.VISIBLE);

        title.setText("Verification failed");
        message.setText(errorMessage);

        // Replace the loading indicator with an animated failure icon.
        showStatusIcon(R.drawable.ic_verification_failed);

        showDialog(false);
    }

    /**
     * Displays the dialog and configures its window appearance
     * according to the requested presentation mode.
     *
     * Compact mode uses a fixed width of 120dp.
     * Standard mode uses 85 percent of the display width.
     *
     * Reuses the existing dialog instance when it is already visible,
     * allowing transitions between presentation modes without
     * creating another dialog.
     *
     * @param compact True for compact mode, false for standard mode.
     */
    private void showDialog(boolean compact) {

        // Avoid showing another dialog when the current one is visible.
        if (!dialog.isShowing()) {
            dialog.show();
        }

        Window window = dialog.getWindow();

        if (window != null) {

            // Remove the default window background so the custom
            // XML layout controls the dialog's visual appearance.
            window.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT)
            );

            int width;

            if (compact) {

                // Convert the compact width from dp to physical pixels.
                float density = window.getContext()
                        .getResources()
                        .getDisplayMetrics()
                        .density;

                width = Math.round(120 * density);

            } else {

                // Set the standard dialog width to 85% of the display.
                width = (int) (
                        window.getContext()
                                .getResources()
                                .getDisplayMetrics()
                                .widthPixels * 0.85
                );
            }

            // Allow the dialog height to adapt to its visible content.
            window.setLayout(
                    width,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }
    }

    /**
     * Replaces the loading indicator with an animated status icon.
     *
     * Resets the icon's scale and opacity before applying
     * a short enlargement and fade-in animation.
     *
     * Used to provide visual feedback for successful and
     * unsuccessful verification operations.
     *
     * @param drawable Drawable resource ID of the status icon.
     */
    private void showStatusIcon(int drawable) {

        // Hide the progress indicator when displaying a result.
        progressBar.setVisibility(View.GONE);

        // Cancel any previous animation before changing the icon.
        statusIcon.animate().cancel();
        statusIcon.setImageResource(drawable);

        // Configure the initial animation appearance.
        statusIcon.setScaleX(0.5f);
        statusIcon.setScaleY(0.5f);
        statusIcon.setAlpha(0f);

        statusIcon.setVisibility(View.VISIBLE);

        // Animate the icon to its normal size and full opacity.
        statusIcon.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(250)
                .start();
    }

    /**
     * Dismisses the currently displayed dialog and cancels
     * any active status icon animation.
     *
     * Used when an operation completes or when the owning
     * activity releases its UI resources.
     */
    public void dismiss() {

        statusIcon.animate().cancel();

        dialog.dismiss();
    }
}
