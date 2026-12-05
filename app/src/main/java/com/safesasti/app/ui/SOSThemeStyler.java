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
 *
 * <p>Responsible for applying idle, neutral preview, emergency preview,
 * active reporting, and restricted reporting themes.
 *
 * <p>Integrates with the Reporter Conduct Management System (RCMS)
 * to display reporting restrictions and cooldown information.
 *
 * <p>Maintains a neutral reporting background while applying
 * category-specific accent colors to interactive components.
 *
 * <p>Preserves Rescue Beacon functionality during reporting
 * restrictions by modifying visual appearance without disabling
 * the SOS button's touch interaction.
 */
public class SOSThemeStyler {

    // Shared background and instructional header.
    private static final String IDLE_BG = "#1E1E1E";

    private static final String IDLE_HINT =
            "SWIPE RED BUTTON\n◄ MEDICAL  |  ▲ FIRE  |  SECURITY ►";

    // Instructional headers for reporting restrictions.
    private static final String RESTRICTED_HINT =
            "REPORTING RESTRICTED";

    private static final String SUSPENDED_HINT =
            "REPORTING SUSPENDED";

    // Neutral SOS button color used during reporting restrictions.
    private static final int RESTRICTED_SOS_COLOR =
            Color.parseColor("#616161");

    // Shared reporting component colors.
    private static final int DARK_TEXT =
            Color.parseColor("#171717");

    private static final int DISABLED_BG =
            Color.parseColor("#333333");

    private static final int DISABLED_TEXT =
            Color.parseColor("#999999");

    // Root layout whose background changes according to the current theme.
    private final View rootLayout;

    // Header displaying instructions and reporting restriction information.
    private final TextView tvHeaderHint;

    // Action button used to submit emergency reports.
    private final Button btnAction;

    // Badge displaying the selected emergency category.
    private final TextView tvEmergencyCategory;

    // Button used to initiate voice recording.
    private final ImageButton btnRecord;

    // View displaying live microphone amplitude samples.
    private final AudioWaveformView audioWaveform;

    // Draggable SOS button shared with the Rescue Beacon.
    private final TextView sosButton;

    // Preserves the original SOS button background tint.
    private final ColorStateList originalSosTint;

    // Tracks whether the restricted reporting theme is active.
    private boolean reportingRestricted = false;

    /**
     * Initializes the theme styler with the required UI components.
     *
     * <p>Preserves the original SOS button background tint so its
     * appearance can be restored after reporting restrictions expire.
     *
     * @param rootLayout Root layout of the reporting interface.
     * @param tvHeaderHint Header displaying swipe instructions.
     * @param btnAction Button used to submit emergency reports.
     * @param tvEmergencyCategory Badge displaying the emergency category.
     * @param btnRecord Microphone recording button.
     * @param audioWaveform View displaying live microphone amplitude.
     * @param sosButton Draggable SOS button used for emergency reporting
     *                  and Rescue Beacon activation.
     */
    public SOSThemeStyler(
            View rootLayout,
            TextView tvHeaderHint,
            Button btnAction,
            TextView tvEmergencyCategory,
            ImageButton btnRecord,
            AudioWaveformView audioWaveform,
            TextView sosButton
    ) {

        this.rootLayout = rootLayout;
        this.tvHeaderHint = tvHeaderHint;
        this.btnAction = btnAction;
        this.tvEmergencyCategory = tvEmergencyCategory;
        this.btnRecord = btnRecord;
        this.audioWaveform = audioWaveform;
        this.sosButton = sosButton;

        // Retain the original tint before applying restriction styling.
        this.originalSosTint =
                sosButton.getBackgroundTintList();
    }

    /**
     * Applies the default idle appearance of the application.
     *
     * <p>Restores the neutral background color and displays
     * instructions for selecting an emergency category.
     *
     * <p>Prevents ordinary idle state transitions from overwriting
     * an active reporting restriction theme.
     */
    public void applyIdleTheme() {

        // Preserve the restricted appearance during active cooldowns.
        if (reportingRestricted) {
            return;
        }

        rootLayout.setBackgroundColor(
                Color.parseColor(IDLE_BG)
        );

        tvHeaderHint.setText(IDLE_HINT);
    }

    /**
     * Restores the neutral preview appearance when the draggable
     * SOS button is within the neutral zone or a gesture is canceled.
     *
     * <p>Reuses the idle theme because both states share
     * the same background color and instructional message.
     *
     * <p>Retains the restricted appearance when reporting
     * privileges are temporarily unavailable.
     */
    public void applyPreviewNeutral() {

        applyIdleTheme();
    }

    /**
     * Applies the preview appearance of the selected emergency category.
     *
     * <p>Uses the background color and instructional message
     * defined in the SOSMode enum.
     *
     * <p>Prevents category-specific previews from overriding
     * the restricted reporting appearance.
     *
     * @param mode Emergency category currently being previewed.
     */
    public void applyPreviewTheme(SOSMode mode) {

        // Prevent emergency category previews during restrictions.
        if (reportingRestricted) {
            return;
        }

        rootLayout.setBackgroundColor(
                mode.previewBgColor
        );

        tvHeaderHint.setText(
                mode.previewHeaderHint
        );
    }

    /**
     * Applies the restricted reporting appearance when an RCMS
     * cooldown or suspension is active.
     *
     * <p>Maintains the neutral background and replaces the red
     * SOS button appearance with a neutral gray tint.
     *
     * <p>Displays the reporting restriction status and remaining
     * cooldown duration using the existing instructional header.
     *
     * <p>Preserves the SOS button's touch interaction to allow
     * Rescue Beacon activation and deactivation.
     *
     * <p>This method manages visual styling only. Reporting
     * restrictions must be enforced by the appropriate controllers
     * and Firestore Security Rules.
     *
     * @param remainingMillis Remaining cooldown duration in milliseconds.
     * @param fullySuspended True when the reporter is serving
     *                       the full 24-hour suspension.
     */
    public void applyRestrictedTheme(
            long remainingMillis,
            boolean fullySuspended
    ) {

        // Track whether the restricted theme is active.
        reportingRestricted = true;

        // Maintain the existing neutral background.
        rootLayout.setBackgroundColor(
                Color.parseColor(IDLE_BG)
        );

        // Apply a neutral gray tint while preserving the circular shape.
        sosButton.setBackgroundTintList(
                ColorStateList.valueOf(RESTRICTED_SOS_COLOR)
        );

        // Display the restriction status and remaining duration.
        updateCooldownTimer(
                remainingMillis,
                fullySuspended
        );
    }

    /**
     * Updates the instructional header with the current reporting
     * restriction status and remaining cooldown duration.
     *
     * <p>Distinguishes temporary reporting restrictions from
     * full reporting suspensions.
     *
     * <p>Formats the remaining duration as HH:MM:SS using
     * the locally calculated countdown.
     *
     * <p>This method performs no Firestore reads or writes.
     *
     * @param remainingMillis Remaining cooldown duration in milliseconds.
     * @param fullySuspended True when a full suspension is active.
     */
    @SuppressLint("SetTextI18n")
    public void updateCooldownTimer(
            long remainingMillis,
            boolean fullySuspended
    ) {

        // Determine the appropriate restriction header.
        String title = fullySuspended
                ? SUSPENDED_HINT
                : RESTRICTED_HINT;

        // Convert the remaining duration into a readable countdown.
        String remainingTime =
                ReportRateLimitController.formatRemainingTime(
                        remainingMillis
                );

        // Replace the swipe instructions with the restriction countdown.
        tvHeaderHint.setText(
                title + "\n" + remainingTime
        );
    }

    /**
     * Restores the default SOS interface after reporting
     * restrictions have expired.
     *
     * <p>Clears the restricted theme state, restores the original
     * SOS button background tint, and displays the default
     * emergency category selection instructions.
     *
     * <p>Does not independently authorize report submission.
     * Reporting access remains subject to RCMS validation
     * and Firestore Security Rules.
     */
    public void restoreNormalTheme() {

        // Clear the restricted visual state.
        reportingRestricted = false;

        // Restore the original SOS button appearance.
        sosButton.setBackgroundTintList(
                originalSosTint
        );

        // Restore the default background and swipe instructions.
        applyIdleTheme();
    }

    /**
     * Determines whether the restricted reporting theme
     * is currently being displayed.
     *
     * <p>Represents the visual state of the interface rather
     * than authoritative reporting permission.
     *
     * @return True when the restricted theme is active.
     */
    public boolean isReportingRestricted() {

        return reportingRestricted;
    }

    /**
     * Applies the active reporting appearance based on the
     * selected emergency category.
     *
     * <p>Maintains a neutral dark background while applying
     * category-specific colors to the emergency badge,
     * microphone button, live audio waveform, and submission button.
     *
     * <p>Prevents the reporting theme from overriding an
     * active reporting restriction.
     *
     * @param mode Selected emergency reporting category.
     */
    @SuppressLint("SetTextI18n")
    public void applyReportingTheme(SOSMode mode) {

        // Preserve the restricted appearance during active cooldowns.
        if (reportingRestricted) {
            return;
        }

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
     *
     * <p>Preserves the existing drawable shapes while changing
     * their colors according to the selected emergency category.
     *
     * <p>Configures the live audio waveform to display the category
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
     *
     * <p>Displays the emergency category accent when enabled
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