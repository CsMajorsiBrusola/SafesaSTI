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

public class VerificationDialogController {

    private final Dialog dialog;
    private final ProgressBar progressBar;
    private final ImageView statusIcon;
    private final TextView title;
    private final TextView message;

    public VerificationDialogController(Context context) {

        dialog = new Dialog(context);

        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_verification);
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

    @SuppressLint("SetTextI18n")
    public void showLoading() {

        statusIcon.animate().cancel();

        progressBar.setVisibility(View.VISIBLE);
        statusIcon.setVisibility(View.GONE);

        title.setText("Verifying your details");

        message.setText(
                "Please wait while we verify your school identification number."
        );

        dialog.show();

        Window window = dialog.getWindow();

        if (window != null) {

            window.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT));

            int width = (int) (
                    window.getContext().getResources()
                            .getDisplayMetrics().widthPixels * 0.85
            );

            window.setLayout(
                    width,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }
    }

    @SuppressLint("SetTextI18n")
    public void showSuccess() {

        title.setText("Verification successful");

        message.setText(
                "Your school record has been successfully validated."
        );

        showStatusIcon(R.drawable.ic_verification_success);
    }

    @SuppressLint("SetTextI18n")
    public void showFailure(String errorMessage) {

        title.setText("Verification failed");
        message.setText(errorMessage);

        showStatusIcon(R.drawable.ic_verification_failed);
    }

    private void showStatusIcon(int drawable) {

        progressBar.setVisibility(View.GONE);

        statusIcon.animate().cancel();
        statusIcon.setImageResource(drawable);

        statusIcon.setScaleX(0.5f);
        statusIcon.setScaleY(0.5f);
        statusIcon.setAlpha(0f);

        statusIcon.setVisibility(View.VISIBLE);

        statusIcon.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(250)
                .start();
    }

    public void dismiss() {
        dialog.dismiss();
    }
}