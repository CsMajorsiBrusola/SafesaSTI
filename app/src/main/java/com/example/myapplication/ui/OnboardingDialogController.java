package com.example.myapplication.ui;

import android.content.Context;
import androidx.appcompat.app.AlertDialog;
import com.example.myapplication.R;

public class OnboardingDialogController {

    public interface OnboardingDialogListener {
        void onTermsAccepted();
        void onDetailsConfirmed(String id, String role);
        void onDetailsRejected();
    }

    private final Context context;
    private final OnboardingDialogListener listener;

    public OnboardingDialogController(Context context, OnboardingDialogListener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void showTermsDialog(boolean alreadyAccepted) {
        AlertDialog.Builder dialog = new AlertDialog.Builder(context)
                .setTitle(R.string.terms_title)
                .setMessage(R.string.terms_body);

        if (alreadyAccepted) {
            dialog.setPositiveButton(R.string.close_terms, null);
        } else {
            dialog.setNegativeButton(android.R.string.cancel, null);
            dialog.setPositiveButton(R.string.agree_to_terms, (ignored, which) -> {
                if (listener != null) {
                    listener.onTermsAccepted();
                }
            });
        }

        dialog.show();
    }

    public void showIdConfirmationDialog(String id, String role) {
        String message = "You entered " + id + " as your identification number "
                + "and selected " + role + " as your role. "
                + "Are these details correct?";

        new AlertDialog.Builder(context)
                .setTitle("Confirm your identification details")
                .setMessage(message)
                .setNegativeButton("Go back", (dialog, which) -> {
                    if (listener != null) {
                        listener.onDetailsRejected();
                    }
                })
                .setPositiveButton("Confirm", (dialog, which) -> {
                    if (listener != null) {
                        listener.onDetailsConfirmed(id, role);
                    }
                })
                .show();
    }
}