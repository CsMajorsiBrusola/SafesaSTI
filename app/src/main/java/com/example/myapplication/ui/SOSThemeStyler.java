package com.example.myapplication.ui;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import com.example.myapplication.model.SOSMode;

public class SOSThemeStyler {

    private static final String IDLE_BG = "#1E1E1E";
    private static final String IDLE_HINT = "False reports will be subject to disciplinary action in accordance with school policies.";

    private final View rootLayout;
    private final TextView tvSwipeHint;
    private final Button btnAction;

    public SOSThemeStyler(View rootLayout, TextView tvSwipeHint, Button btnAction) {
        this.rootLayout = rootLayout;
        this.tvSwipeHint = tvSwipeHint;
        this.btnAction = btnAction;
    }

    public void applyIdleTheme() {
        rootLayout.setBackgroundColor(Color.parseColor(IDLE_BG));
        tvSwipeHint.setText(IDLE_HINT);
    }

    public void applyPreviewNeutral() {
        rootLayout.setBackgroundColor(Color.parseColor(IDLE_BG));
        tvSwipeHint.setText(IDLE_HINT);
    }

    @SuppressLint("SetTextI18n")
    public void applyPreviewTheme(SOSMode mode) {
        switch (mode) {
            case MEDICAL:
                rootLayout.setBackgroundColor(Color.parseColor("#2B2815"));
                tvSwipeHint.setText("◄ Release for Medical SOS");
                break;
            case SECURITY:
                rootLayout.setBackgroundColor(Color.parseColor("#15232B"));
                tvSwipeHint.setText("Release for Security SOS ►");
                break;
            case FIRERESCUE:
                rootLayout.setBackgroundColor(Color.parseColor("#152B18"));
                tvSwipeHint.setText("▲ Release for Fire & Rescue SOS");
                break;
        }
    }

    @SuppressLint("SetTextI18n")
    public void applyReportingTheme(SOSMode mode) {
        btnAction.setText("Send");
        switch (mode) {
            case MEDICAL:
                rootLayout.setBackgroundColor(Color.parseColor("#FFFFEB3B"));
                btnAction.setBackgroundColor(Color.parseColor("#0055FF"));
                btnAction.setTextColor(Color.WHITE);
                break;
            case SECURITY:
                rootLayout.setBackgroundColor(Color.parseColor("#0088CC"));
                btnAction.setBackgroundColor(Color.parseColor("#FFFFEB3B"));
                btnAction.setTextColor(Color.BLACK);
                break;
            case FIRERESCUE:
                rootLayout.setBackgroundColor(Color.parseColor("#2E7D32"));
                btnAction.setBackgroundColor(Color.parseColor("#FFFFEB3B"));
                btnAction.setTextColor(Color.BLACK);
                break;
        }
    }
}