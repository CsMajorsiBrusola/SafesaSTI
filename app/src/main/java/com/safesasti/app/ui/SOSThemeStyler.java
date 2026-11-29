package com.safesasti.app.ui;

import android.annotation.SuppressLint;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.TextView;

import com.safesasti.app.model.SOSMode;

/**
 * Manages the visual styling of the emergency reporting interface.
 * <p>
 * Responsible for applying idle, neutral preview, emergency preview,
 * and active reporting themes.
 * <p>
 * Maintains a neutral reporting background while applying
 * category-specific accent colors to interactive components.
 */
public class SOSThemeStyler {

    // Shared background and instructional header.
    private static final String IDLE_BG = "#1E1E1E";

    private static final String IDLE_HINT =
            "SWIPE RED BUTTON\n◄ MEDICAL  |  ▲ FIRE  |  SECURITY ►";

    // Shared reporting component colors.
    private static final int DARK_TEXT =
            Color.parseColor("#171717");

    private static final int DISABLED_BG =
            Color.parseColor("#333333");

    private static final int DISABLED_TEXT =
            Color.parseColor("#999999");

    // Root layout whose background changes according to the current theme.
    private final View rootLayout;

    // Header displaying instructions during idle and preview states.
    private final TextView tvHeaderHint;

    // Action button used to submit emergency reports.
    private final Button btnAction;

    // Badge displaying the selected emergency category.
    private final TextView tvEmergencyCategory;

    // Button used to initiate voice recording.
    private final ImageButton btnRecord;

    // View displaying live microphone amplitude samples.
    private final AudioWaveformView audioWaveform;

    /**
     * Initializes the theme styler with the required UI components.
     *
     * @param rootLayout Root layout of the reporting interface.
     * @param tvHeaderHint Header displaying swipe instructions.
     * @param btnAction Button used to submit emergency reports.
     * @param tvEmergencyCategory Badge displaying the emergency category.
     * @param btnRecord Microphone recording button.
     * @param audioWaveform View displaying live microphone amplitude.
     */
    public SOSThemeStyler(
            View rootLayout,
            TextView tvHeaderHint,
            Button btnAction,
            TextView tvEmergencyCategory,
            ImageButton btnRecord,
            AudioWaveformView audioWaveform
    ) {

        this.rootLayout = rootLayout;
        this.tvHeaderHint = tvHeaderHint;
        this.btnAction = btnAction;
        this.tvEmergencyCategory = tvEmergencyCategory;
        this.btnRecord = btnRecord;
        this.audioWaveform = audioWaveform;
    }
    /**
     * Applies the default idle appearance of the application.
     * <p>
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
     * <p>
     * Reuses the idle theme because both states share
     * the same background color and instructional message.
     */
    public void applyPreviewNeutral() {

        applyIdleTheme();
    }

    /**
     * Applies the preview appearance of the selected emergency category.
     * <p>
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
     * <p>
     * Maintains a neutral dark background while applying
     * category-specific colors to the emergency badge,
     * microphone button, live audio waveform, and submission button.
     *
     * @param mode Selected emergency reporting category.
     */
    @SuppressLint("SetTextI18n")
    public void applyReportingTheme(SOSMode mode) {

        // Maintain a consistent dark reporting background.
        rootLayout.setBackgroundColor(
                Color.parseColor(IDLE_BG)
        );

        btnAction.setText("Send report");
        btnAction.setAllCaps(false);

        // Apply the visual identity of the selected category.
        switch (mode) {

            case MEDICAL:
                applyCategoryStyle(
                        "MEDICAL SOS",
                        "#FACC15",
                        "#332D15"
                );
                break;

            case SECURITY:
                applyCategoryStyle(
                        "SECURITY SOS",
                        "#38BDF8",
                        "#142F40"
                );
                break;

            case FIRERESCUE:
                applyCategoryStyle(
                        "FIRE & RESCUE",
                        "#4ADE80",
                        "#173B23"
                );
                break;
        }
    }

    /**
     * Applies reusable category-specific styling to the
     * reporting interface.
     * <p>
     * Preserves the existing drawable shapes while changing
     * their colors according to the selected emergency category.
     * <p>
     * Configures the live audio waveform to display the category
     * accent whenever voice recording is active.
     *
     * @param categoryLabel Emergency category displayed in the badge.
     * @param accentHex Primary accent color of the category.
     * @param badgeHex Background color of the category badge.
     */
    private void applyCategoryStyle(
            String categoryLabel,
            String accentHex,
            String badgeHex
    ) {

        int accentColor = Color.parseColor(accentHex);
        int badgeColor = Color.parseColor(badgeHex);

        // Configure the emergency category badge.
        tvEmergencyCategory.setText(categoryLabel);
        tvEmergencyCategory.setTextColor(accentColor);

        tvEmergencyCategory.setBackgroundTintList(
                ColorStateList.valueOf(badgeColor)
        );

        // Apply the category accent to the microphone button.
        btnRecord.setBackgroundTintList(
                ColorStateList.valueOf(accentColor)
        );

        // Maintain a contrasting microphone icon.
        btnRecord.setImageTintList(
                ColorStateList.valueOf(DARK_TEXT)
        );

        // Configure the live waveform's active recording color.
        audioWaveform.setWaveformColor(accentColor);

        // Configure the submission button's enabled and disabled colors.
        applyActionButtonStyle(accentColor);
    }

    /**
     * Configures the submission button's visual states.
     * <p>
     * Displays the emergency category accent when enabled
     * and a neutral gray appearance when disabled.
     *
     * @param accentColor Primary accent color of the category.
     */
    private void applyActionButtonStyle(int accentColor) {

        int[][] states = new int[][] {
                new int[] {-android.R.attr.state_enabled},
                new int[] {}
        };

        int[] backgroundColors = new int[] {
                DISABLED_BG,
                accentColor
        };

        int[] textColors = new int[] {
                DISABLED_TEXT,
                DARK_TEXT
        };

        // Automatically update the background based on button state.
        btnAction.setBackgroundTintList(
                new ColorStateList(states, backgroundColors)
        );

        // Maintain readable text in both button states.
        btnAction.setTextColor(
                new ColorStateList(states, textColors)
        );
    }
}