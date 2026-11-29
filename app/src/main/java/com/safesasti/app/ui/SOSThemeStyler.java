package com.safesasti.app.ui;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import com.safesasti.app.model.SOSMode;

/**
 * Manages the visual styling of the emergency reporting interface.
 *
 * Responsible for applying idle, neutral preview, emergency preview,
 * and active reporting themes.
 *
 * Updates background colors, header messages, and action button
 * styling according to the selected emergency category.
 */
public class SOSThemeStyler {

    // Default background color and instructional header message.
    private static final String IDLE_BG = "#1E1E1E";
    private static final String IDLE_HINT =
            "SWIPE RED BUTTON\n◄ MEDICAL  |  ▲ FIRE  |  SECURITY ►";

    // Root layout whose background changes according to the current theme.
    private final View rootLayout;

    // Header displaying instructions or the selected emergency category.
    private final TextView tvHeaderHint;

    // Action button used to submit emergency reports.
    private final Button btnAction;

    /**
     * Initializes the theme styler with the required UI components.
     *
     * @param rootLayout Root layout of the emergency reporting interface.
     * @param tvHeaderHint TextView displaying instructions and category labels.
     * @param btnAction Button used to submit emergency reports.
     */
    public SOSThemeStyler(
            View rootLayout,
            TextView tvHeaderHint,
            Button btnAction
    ) {

        this.rootLayout = rootLayout;
        this.tvHeaderHint = tvHeaderHint;
        this.btnAction = btnAction;
    }

    /**
     * Applies the default idle appearance of the application.
     *
     * Restores the neutral background color and displays
     * instructions for selecting an emergency category.
     */
    public void applyIdleTheme() {

        rootLayout.setBackgroundColor(
                Color.parseColor(IDLE_BG)
        );

        tvHeaderHint.setText(IDLE_HINT);
    }

    /**
     * Restores the neutral preview appearance when the draggable
     * SOS button is within the neutral zone or a gesture is cancelled.
     *
     * Reuses the idle theme because both states share
     * the same background color and instructional message.
     */
    public void applyPreviewNeutral() {

        applyIdleTheme();
    }

    /**
     * Applies the preview appearance of the selected emergency category.
     *
     * Uses the background color and instructional message
     * defined in the SOSMode enum.
     *
     * @param mode Emergency category currently being previewed.
     */
    public void applyPreviewTheme(SOSMode mode) {

        rootLayout.setBackgroundColor(mode.previewBgColor);
        tvHeaderHint.setText(mode.previewHeaderHint);
    }


    /**
     * Applies the active reporting appearance based on the
     * selected emergency category.
     *
     * Uses complementary button colors to maintain visual
     * consistency with each category's background.
     *
     * @param mode Selected emergency reporting category.
     */
    @SuppressLint("SetTextI18n")
    public void applyReportingTheme(SOSMode mode) {

        // Configure shared reporting appearance.
        btnAction.setText("Send");
        btnAction.setTextColor(Color.BLACK);
        rootLayout.setBackgroundColor(mode.previewBgColor);

        // Apply category-specific button colors and header messages.
        switch (mode) {

            case MEDICAL:
                btnAction.setBackgroundColor(
                        Color.parseColor("#FACC15")
                );
                tvHeaderHint.setText("MEDICAL SOS");
                break;

            case SECURITY:
                btnAction.setBackgroundColor(
                        Color.parseColor("#38BDF8")
                );
                tvHeaderHint.setText("SECURITY SOS");
                break;

            case FIRERESCUE:
                btnAction.setBackgroundColor(
                        Color.parseColor("#4ADE80")
                );
                tvHeaderHint.setText("FIRE & RESCUE SOS");
                break;
        }
    }
}
