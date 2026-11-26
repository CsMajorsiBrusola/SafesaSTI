package com.example.myapplication.ui;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import com.example.myapplication.model.SOSMode;

public class SOSThemeStyler {

    private static final String IDLE_BG = "#1E1E1E";
    private static final String IDLE_HINT = "SWIPE RED BUTTON\n◄ MEDICAL  |  ▲ FIRE  |  SECURITY ►";

    private final View rootLayout;
    private final TextView tvHeaderHint;
    private final Button btnAction;

    public SOSThemeStyler(View rootLayout, TextView tvHeaderHint, Button btnAction) {
        this.rootLayout = rootLayout;
        this.tvHeaderHint = tvHeaderHint;
        this.btnAction = btnAction;
    }

    public void applyIdleTheme() {
        rootLayout.setBackgroundColor(Color.parseColor(IDLE_BG));
        tvHeaderHint.setText(IDLE_HINT);
    }

    public void applyPreviewNeutral() {
        rootLayout.setBackgroundColor(Color.parseColor(IDLE_BG));
        tvHeaderHint.setText(IDLE_HINT);
    }

    public void applyPreviewTheme(SOSMode mode) {
        rootLayout.setBackgroundColor(mode.previewBgColor);
        tvHeaderHint.setText(mode.previewHeaderHint);
    }

    @SuppressLint("SetTextI18n")
    public void applyReportingTheme(SOSMode mode) {
        btnAction.setText("Send");
        switch (mode) {
            case MEDICAL:
                rootLayout.setBackgroundColor(Color.parseColor("#59501C"));
                btnAction.setBackgroundColor(Color.parseColor("#0055FF"));
                btnAction.setTextColor(Color.WHITE);
                tvHeaderHint.setText("MEDICAL SOS");
                break;
            case SECURITY:
                rootLayout.setBackgroundColor(Color.parseColor("#1C455E"));
                btnAction.setBackgroundColor(Color.parseColor("#FFFFEB3B"));
                btnAction.setTextColor(Color.BLACK);
                tvHeaderHint.setText("SECURITY SOS");
                break;
            case FIRERESCUE:
                rootLayout.setBackgroundColor(Color.parseColor("#1E5426"));
                btnAction.setBackgroundColor(Color.parseColor("#FFFFEB3B"));
                btnAction.setTextColor(Color.BLACK);
                tvHeaderHint.setText("FIRE & RESCUE SOS");
                break;
        }
    }
}