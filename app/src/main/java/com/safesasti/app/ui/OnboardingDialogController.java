package com.safesasti.app.ui;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.TextView;

import com.safesasti.app.R;

/**
 * Manages custom dialogs displayed during the onboarding process.
 *
 * Responsible for displaying the Terms and Conditions dialog
 * and the user identification confirmation dialog.
 *
 * Communicates user actions to the calling activity through
 * the OnboardingDialogListener interface.
 */
public class OnboardingDialogController {

    /**
     * Callback interface for handling user interactions
     * with the onboarding dialogs.
     */
    public interface OnboardingDialogListener {

        /**
         * Called when the user accepts the Terms and Conditions.
         */
        void onTermsAccepted();

        /**
         * Called when the user confirms their identification details.
         *
         * @param id Confirmed school identification number.
         * @param role Confirmed institutional role.
         */
        void onDetailsConfirmed(String id, String role);

        /**
         * Called when the user chooses to edit their
         * identification details instead of confirming them.
         */
        void onDetailsRejected();
    }

    // Context used to create and display onboarding dialogs.
    private final Context context;

    // Listener responsible for handling dialog interaction events.
    private final OnboardingDialogListener listener;

    /**
     * Initializes the onboarding dialog controller.
     *
     * @param context Context used to display the dialogs.
     * @param listener Callback receiving user interaction events.
     */
    public OnboardingDialogController(
            Context context,
            OnboardingDialogListener listener
    ) {
        this.context = context;
        this.listener = listener;
    }

    /**
     * Displays the custom Terms and Conditions dialog.
     *
     * Updates the acceptance button when the terms have
     * already been accepted and notifies the listener
     * when the user presses the acceptance button.
     *
     * Closing the dialog does not change the existing
     * acceptance status.
     *
     * @param alreadyAccepted Indicates whether the user has
     *                        previously accepted the terms.
     */
    @SuppressLint("SetTextI18n")
    public void showTermsDialog(boolean alreadyAccepted) {

        // Initialize the custom Terms and Conditions dialog.
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_termsandconditions);

        Button btnClose = dialog.findViewById(R.id.btnDeclineTerms);
        Button btnAccept = dialog.findViewById(R.id.btnAcceptTerms);

        // Display the accepted state when the terms
        // have already been acknowledged.
        if (alreadyAccepted) {
            btnAccept.setText("Accepted");
            btnAccept.setBackgroundTintList(
                    ColorStateList.valueOf(
                            Color.parseColor("#2E7D32")
                    )
            );
        }

        // Close the dialog without modifying the acceptance status.
        btnClose.setOnClickListener(v -> dialog.dismiss());

        // Notify the calling activity when the terms are accepted.
        btnAccept.setOnClickListener(v -> {
            dialog.dismiss();

            if (listener != null) {
                listener.onTermsAccepted();
            }
        });

        dialog.show();
        configureDialogWindow(dialog);
    }

    /**
     * Displays a confirmation dialog containing the user's
     * entered identification number and selected institutional role.
     *
     * Allows the user to review their information before
     * proceeding with the verification process.
     *
     * Prevents dismissal by tapping outside the dialog
     * to reduce accidental cancellation.
     *
     * @param id School identification number entered by the user.
     * @param role Institutional role selected by the user.
     */
    public void showIdConfirmationDialog(String id, String role) {

        // Initialize the custom identification confirmation dialog.
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_id_confirmation);
        dialog.setCanceledOnTouchOutside(false);

        TextView tvRole = dialog.findViewById(R.id.tvConfirmRole);
        TextView tvId = dialog.findViewById(R.id.tvConfirmId);
        Button btnEdit = dialog.findViewById(R.id.btnEditDetails);
        Button btnConfirm = dialog.findViewById(R.id.btnConfirmDetails);

        // Display the identification details for user review.
        tvRole.setText(role);
        tvId.setText(id);

        // Return the user to the onboarding form for corrections.
        btnEdit.setOnClickListener(v -> {
            dialog.dismiss();

            if (listener != null) {
                listener.onDetailsRejected();
            }
        });

        // Forward the confirmed details to the calling activity.
        btnConfirm.setOnClickListener(v -> {
            dialog.dismiss();

            if (listener != null) {
                listener.onDetailsConfirmed(id, role);
            }
        });

        dialog.show();
        configureDialogWindow(dialog);
    }

    /**
     * Applies the shared window configuration used by
     * the custom onboarding dialogs.
     *
     * Removes the default Android dialog background to preserve
     * the appearance of the custom XML layout.
     *
     * Configures the window to match the available width
     * and wrap its content vertically.
     *
     * Called after displaying the dialog to ensure that
     * the intended window dimensions are applied.
     *
     * @param dialog Dialog whose window will be configured.
     */
    private void configureDialogWindow(Dialog dialog) {

        Window window = dialog.getWindow();

        if (window != null) {
            window.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT)
            );

            window.setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }
    }
}
