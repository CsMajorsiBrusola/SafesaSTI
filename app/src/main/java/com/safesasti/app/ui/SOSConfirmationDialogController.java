
package com.safesasti.app.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.TextView;

import com.safesasti.app.R;

/**
 * Manages the confirmation dialog displayed after a successful
 * emergency report submission.
 *
 * Supports automatic dismissal after a configurable duration,
 * manual dismissal through inside or outside taps, and dismissal
 * through the Android Back button.
 *
 * Notifies the calling activity when the dialog is dismissed
 * so the application can return to its idle state.
 */
public class SOSConfirmationDialogController {

    // Dialog configuration and dismissal callback.
    private final Context context;
    private final long autoDismissMs;
    private final Runnable onDismissedCallback;

    // Schedules automatic dismissal on the main UI thread.
    private final Handler handler = new Handler(Looper.getMainLooper());

    // Reference to the current confirmation dialog.
    private Dialog dialog;

    /**
     * Initializes the confirmation dialog controller with
     * its display context, automatic dismissal duration,
     * and dismissal callback.
     *
     * @param context Activity context used to create the dialog.
     * @param autoDismissMs Automatic dismissal duration in milliseconds.
     * @param onDismissedCallback Callback invoked when the dialog is dismissed.
     */
    public SOSConfirmationDialogController(
            Context context,
            long autoDismissMs,
            Runnable onDismissedCallback) {

        this.context = context;
        this.autoDismissMs = autoDismissMs;
        this.onDismissedCallback = onDismissedCallback;
    }

    /**
     * Displays the emergency report submission confirmation dialog.
     *
     * Dismisses any existing dialog before creating a new instance,
     * applies the custom XML layout, configures manual dismissal,
     * and schedules automatic dismissal.
     *
     * Invokes the dismissal callback regardless of how the
     * dialog is dismissed.
     */
    public void show() {
        show(0, 0);
    }

    public void show(int titleRes, int messageRes) {

        // Dismiss any existing confirmation dialog to prevent stacking.
        dismiss();

        dialog = new Dialog(context);

        // Remove the default Android dialog title.
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        // Apply the custom confirmation dialog layout.
        dialog.setContentView(R.layout.dialog_sos_confirmation);
        if (titleRes != 0) {
            ((TextView) dialog.findViewById(R.id.submissionConfirmationTitle)).setText(titleRes);
            ((TextView) dialog.findViewById(R.id.tvDispatchNotice)).setText(messageRes);
        }

        // Allow dismissal when the user taps outside the dialog.
        dialog.setCanceledOnTouchOutside(true);

        Window window = dialog.getWindow();

        if (window != null) {

            // Use a transparent window background so the CardView's
            // rounded corners remain visible.
            window.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT)
            );

            // Allow the custom layout to determine its content height.
            window.setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }

        // Allow the user to dismiss the dialog by tapping its content.
        dialog.findViewById(R.id.dialogContentContainer)
                .setOnClickListener(v -> dialog.dismiss());

        // Handle automatic and manual dismissal through one callback.
        dialog.setOnDismissListener(d -> {

            // Cancel pending automatic dismissal callbacks.
            handler.removeCallbacksAndMessages(null);

            // Notify the calling activity that confirmation has ended.
            onDismissedCallback.run();
        });

        dialog.show();

        // Schedule automatic dismissal after the configured duration.
        handler.postDelayed(this::dismiss, autoDismissMs);
    }

    /**
     * Dismisses the currently displayed confirmation dialog.
     *
     * Removes pending automatic dismissal callbacks before
     * closing the dialog.
     *
     * If the dialog is visible, dismissal triggers its registered
     * OnDismissListener and notifies the calling activity.
     *
     * Does nothing to the dialog if it has not been created
     * or is no longer visible.
     */
    public void dismiss() {

        // Prevent scheduled dismissal from executing unnecessarily.
        handler.removeCallbacksAndMessages(null);

        if (dialog != null && dialog.isShowing()) {

            dialog.dismiss();
        }
    }
}
