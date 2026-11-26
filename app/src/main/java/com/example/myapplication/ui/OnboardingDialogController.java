package com.example.myapplication.ui;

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

    @SuppressLint("SetTextI18n")
    public void showTermsDialog(boolean alreadyAccepted) {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_termsandconditions);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }

        Button btnClose = dialog.findViewById(R.id.btnDeclineTerms);
        Button btnAccept = dialog.findViewById(R.id.btnAcceptTerms);

        if (alreadyAccepted) {
            btnAccept.setText("Accepted");
            btnAccept.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#2E7D32")));
        }

        btnClose.setOnClickListener(v -> dialog.dismiss());

        btnAccept.setOnClickListener(v -> {
            dialog.dismiss();
            if (listener != null) {
                listener.onTermsAccepted();
            }
        });

        dialog.show();
    }

    public void showIdConfirmationDialog(String id, String role) {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_id_confirmation);
        dialog.setCanceledOnTouchOutside(false);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }

        TextView tvRole = dialog.findViewById(R.id.tvConfirmRole);
        TextView tvId = dialog.findViewById(R.id.tvConfirmId);
        Button btnEdit = dialog.findViewById(R.id.btnEditDetails);
        Button btnConfirm = dialog.findViewById(R.id.btnConfirmDetails);

        tvRole.setText(role);
        tvId.setText(id);

        btnEdit.setOnClickListener(v -> {
            dialog.dismiss();
            if (listener != null) {
                listener.onDetailsRejected();
            }
        });

        btnConfirm.setOnClickListener(v -> {
            dialog.dismiss();
            if (listener != null) {
                listener.onDetailsConfirmed(id, role);
            }
        });

        dialog.show();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT)
            );

            dialog.getWindow().setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }
    }
}