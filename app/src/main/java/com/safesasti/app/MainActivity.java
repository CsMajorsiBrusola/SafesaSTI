package com.safesasti.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.messaging.FirebaseMessaging;

import com.safesasti.app.audio.RescueBeaconController;
import com.safesasti.app.audio.RescueBeaconService;
import com.safesasti.app.audio.VoiceRecorderController;
import com.safesasti.app.data.ReportRepository;
import com.safesasti.app.data.UserSessionManager;
import com.safesasti.app.messaging.NotificationTopicManager;
import com.safesasti.app.model.AppState;
import com.safesasti.app.model.SOSMode;
import com.safesasti.app.ui.AudioWaveformView;
import com.safesasti.app.ui.RadialDragController;
import com.safesasti.app.ui.ReportRateLimitController;
import com.safesasti.app.ui.EmergencyHotlinesController;
import com.safesasti.app.ui.ReporterProfileController;
import com.safesasti.app.ui.RescueBeaconWaveView;
import com.safesasti.app.ui.SOSConfirmationDialogController;
import com.safesasti.app.ui.SOSThemeStyler;
import com.safesasti.app.ui.VerificationDialogController;

/**
 * Main activity responsible for managing the emergency reporting interface.
 *
 * <p>Coordinates emergency category selection, voice recording, report
 * submission, submission delay handling, confirmation dialogs,
 * Rescue Beacon activation, and application state transitions.
 *
 * <p>Integrates the Reporter Conduct Management System (RCMS)
 * to enforce reporting cooldowns and suspensions while preserving
 * Rescue Beacon functionality and incoming notifications.
 *
 * <p>Delegates specialized operations to controllers and repositories
 * to separate UI management from recording and database operations.
 */
public class MainActivity extends AppCompatActivity {

    // Duration before the confirmation dialog automatically dismisses.
    private static final long CONFIRMATION_TIMEOUT_MS = 5000L;

    // Duration before displaying a submission delay warning.
    private static final long SUBMISSION_TIMEOUT_MS = 10_000L;

    // Main reporting interface components.
    private RelativeLayout layoutDraggableSOS;
    private LinearLayout layoutReportingForm;
    private Button btnAction;
    private ImageButton recordButton;

    // Controllers responsible for specialized UI and recording operations.
    private SOSThemeStyler themeStyler;
    private RadialDragController dragController;
    private RescueBeaconController rescueBeaconController;

    // Manages reporting restrictions and cooldown synchronization.
    private ReportRateLimitController rateLimitController;
    private ReporterProfileController reporterProfileController;
    private View reporterProfileShortcut;
    private View emergencyHotlinesShortcut;
    private EmergencyHotlinesController emergencyHotlinesController;

    // Visual feedback and existing header for the Rescue Beacon.
    private RescueBeaconWaveView rescueBeaconWaveView;
    private TextView beaconHeader;
    private View[] idleGuidance;
    private boolean beaconReceiverRegistered;

    // Gives hold feedback priority over service playback animations.
    private boolean beaconHoldInProgress;

    // Preserves category preview instructions during playback broadcasts.
    private boolean categoryPreviewActive;

    /**
     * Receives Rescue Beacon service state changes while
     * the activity is visible.
     */
    private final BroadcastReceiver beaconStateReceiver =
            new BroadcastReceiver() {

                @Override
                public void onReceive(
                        Context context,
                        Intent intent
                ) {

                    if (RescueBeaconService.ACTION_STATE_CHANGED
                            .equals(intent.getAction())) {

                        synchronizeBeaconUi();
                    }
                }
            };

    /**
     * Requests optional notification access without
     * blocking offline Rescue Beacon playback.
     */
    private final ActivityResultLauncher<String>
            notificationPermissionLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.RequestPermission(),
                    granted -> {
                        // In-app toggle remains available if denied.
                    }
            );

    private VoiceRecorderController voiceController;
    private final ActivityResultLauncher<String> escalationMicrophonePermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (reporterProfileController != null) {
                    reporterProfileController.onEscalationMicrophonePermissionResult(granted);
                }
            });
    private SOSConfirmationDialogController confirmationDialog;

    // Components responsible for report submission and loading feedback.
    private ReportRepository reportRepository;
    private VerificationDialogController submissionDialog;

    // Retains the same report ID throughout submission retries.
    private String currentReportId;

    // Tracks the selected emergency category and application state.
    private SOSMode activeMode = null;
    private AppState currentState = AppState.IDLE;

    // Executes submission timeout callbacks on the main UI thread.
    private final Handler submissionHandler =
            new Handler(Looper.getMainLooper());

    /**
     * Displays a warning when report submission exceeds
     * the configured timeout threshold.
     *
     * <p>This warning does not cancel the pending Firestore
     * operation or initiate another submission.
     */
    private final Runnable submissionTimeoutRunnable = () -> {

        // Prevent UI updates when the activity is being destroyed.
        if (isFinishing() || isDestroyed()) {
            return;
        }

        // Display the warning only while submission is pending.
        if (currentState == AppState.SUBMITTING
                && submissionDialog != null) {

            submissionDialog.showSubmissionDelayed();
        }
    };

    /**
     * Registers the current installation with Firebase Cloud
     * Messaging and synchronizes institutional notification topics.
     *
     * <p>Notification registration remains independent of
     * reporting cooldowns and suspensions.
     */
    private void registerFcm() {

        Log.e("FCM", "registerFcm() called");

        FirebaseMessaging.getInstance()
                .register()
                .addOnCompleteListener(task -> {

                    if (!task.isSuccessful()) {

                        Log.e(
                                "FCM",
                                "FCM registration failed.",
                                task.getException()
                        );

                        return;
                    }

                    Log.e(
                            "FCM",
                            "FCM registration successful."
                    );

                    // Retrieve the authenticated user's local session.
                    UserSessionManager sessionManager =
                            new UserSessionManager(
                                    getApplicationContext()
                            );

                    String role = sessionManager.getUserRole();

                    Log.e(
                            "FCM",
                            "Retrieved user role: " + role
                    );

                    // Synchronize topics based on the stored role.
                    if (role != null && !role.trim().isEmpty()) {

                        NotificationTopicManager
                                .synchronizeTopics(role);

                    } else {

                        NotificationTopicManager.unsubscribeAll();

                        Log.e(
                                "FCM",
                                "No valid user role found."
                        );
                    }
                });
    }

    /**
     * Initializes the main activity, reporting components,
     * UI controllers, and navigation behavior.
     *
     * <p>Restores locally cached reporting restrictions
     * before initializing notification functionality.
     *
     * @param savedInstanceState Previously saved activity state,
     *                           if available.
     */
    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_main);

        Log.e(
                "SafeFCM",
                "MainActivity onCreate executed"
        );

        // Initialize the report repository and submission dialog.
        reportRepository = new ReportRepository(this);

        submissionDialog =
                new VerificationDialogController(this);

        bindAndInitializeControllers();
        setupIdleShortcuts();

        setupActionButton();

        setupBackNavigation();

        // Display the default SOS interface.
        resetToIdle();

        // Restore and synchronize RCMS reporting restrictions.
        initializeRateLimitController();

        // Request notification permission.
        requestBeaconNotificationPermission();

        // Register the device with Firebase Cloud Messaging.
        if (!BuildConfig.ESCALATION_EMULATOR) {
            registerFcm();
        }
    }

    private void setupIdleShortcuts() {
        reporterProfileController = new ReporterProfileController(this,
                () -> escalationMicrophonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO),
                CONFIRMATION_TIMEOUT_MS);
        findViewById(R.id.btnReporterProfile).setOnClickListener(view -> {
            if (canOpenIdleShortcuts()) {
                reporterProfileController.show();
            }
        });

        emergencyHotlinesController = new EmergencyHotlinesController(this);
        findViewById(R.id.btnEmergencyHotlines).setOnClickListener(view -> {
            if (canOpenIdleShortcuts()) {
                emergencyHotlinesController.show();
            }
        });

        reporterProfileShortcut = findViewById(R.id.shortcutReporterProfile);
        emergencyHotlinesShortcut = findViewById(R.id.shortcutEmergencyHotlines);
        View root = findViewById(R.id.rootLayout);
        View footer = findViewById(R.id.tvFooterWarning);
        applyIdleShortcutInsets(root, footer, reporterProfileShortcut, false);
        applyIdleShortcutInsets(root, footer, emergencyHotlinesShortcut, true);
        ViewCompat.requestApplyInsets(root);
    }

    private void applyIdleShortcutInsets(View root, View footer, View shortcut, boolean atStart) {
        RelativeLayout.LayoutParams initial = (RelativeLayout.LayoutParams) shortcut.getLayoutParams();
        int bottomMargin = initial.bottomMargin;
        int footerBottomMargin = ((RelativeLayout.LayoutParams) footer.getLayoutParams()).bottomMargin;
        int sideMargin = atStart ? initial.getMarginStart() : initial.getMarginEnd();
        ViewCompat.setOnApplyWindowInsetsListener(shortcut, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            boolean rtl = root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            int safeSide = atStart != rtl ? safe.left : safe.right;
            int sidePadding = atStart ? root.getPaddingStart() : root.getPaddingEnd();
            int bottom = Math.max(bottomMargin,
                    safe.bottom - root.getPaddingBottom() - footerBottomMargin);
            int side = sideMargin + Math.max(0, safeSide - sidePadding);
            RelativeLayout.LayoutParams params = (RelativeLayout.LayoutParams) view.getLayoutParams();
            int currentSide = atStart ? params.getMarginStart() : params.getMarginEnd();
            if (params.bottomMargin != bottom || currentSide != side) {
                params.bottomMargin = bottom;
                if (atStart) {
                    params.setMarginStart(side);
                } else {
                    params.setMarginEnd(side);
                }
                view.setLayoutParams(params);
            }
            return insets;
        });
    }

    private boolean canOpenIdleShortcuts() {
        return currentState == AppState.IDLE && !categoryPreviewActive && !beaconHoldInProgress
                && !rescueBeaconController.isActive();
    }

    /**
     * Binds XML layout components to Java references and initializes
     * controllers responsible for emergency category selection,
     * theme management, voice recording, Rescue Beacon activation,
     * and confirmation dialogs.
     */
    @SuppressLint("UseCompatTextViewDrawableApis")
    private void bindAndInitializeControllers() {

        layoutDraggableSOS =
                findViewById(R.id.layoutDraggableSOS);

        layoutReportingForm =
                findViewById(R.id.layoutReportingForm);

        btnAction =
                findViewById(R.id.btnAction);

        // Return to idle whenever the confirmation dialog dismisses.
        confirmationDialog =
                new SOSConfirmationDialogController(
                        this,
                        CONFIRMATION_TIMEOUT_MS,
                        this::resetToIdle
                );

        RelativeLayout rootLayout =
                findViewById(R.id.rootLayout);

        TextView headerHint =
                findViewById(R.id.tvHeaderTitle);

        beaconHeader = headerHint;
        idleGuidance = new View[] {
                findViewById(R.id.tvIdleDragHint),
                findViewById(R.id.tvIdleMedical),
                findViewById(R.id.tvIdleFire),
                findViewById(R.id.tvIdleSecurity),
                findViewById(R.id.tvIdleBeaconHint)
        };

        rescueBeaconWaveView =
                findViewById(R.id.viewRescueBeaconWave);

        TextView emergencyCategory =
                findViewById(R.id.tvEmergencyCategory);

        TextView recordStatus =
                findViewById(R.id.tvRecordStatus);

        // Bind the elapsed recording timer and live audio waveform.
        TextView recordingTimer =
                findViewById(R.id.tvRecordingTimer);

        AudioWaveformView audioWaveform =
                findViewById(R.id.viewAudioWaveform);

        recordButton =
                findViewById(R.id.btnRecord);

        TextView sosButton =
                findViewById(R.id.btnSos);

        // Configure the reusable back button.
        TextView btnBack =
                findViewById(R.id.btnBack);

        btnBack.setTextColor(Color.WHITE);

        btnBack.setCompoundDrawableTintList(
                ColorStateList.valueOf(Color.WHITE)
        );

        // Reuse the existing system Back navigation behavior.
        btnBack.setOnClickListener(
                v -> getOnBackPressedDispatcher()
                        .onBackPressed()
        );

        // Initialize emergency category and RCMS theme management.
        themeStyler = new SOSThemeStyler(
                rootLayout,
                headerHint,
                btnAction,
                emergencyCategory,
                recordButton,
                audioWaveform,
                sosButton
        );

        // Configure voice recording with a maximum duration of 15 seconds.
        voiceController = new VoiceRecorderController(
                recordButton,
                recordStatus,
                recordingTimer,
                audioWaveform,
                15_000,
                new VoiceRecorderController.RecordingListener() {

                    /**
                     * Updates the Send report button according to
                     * recording availability and reporting restrictions.
                     *
                     * @param canSubmit True when audio is ready
                     *                  for submission.
                     */
                    @Override
                    public void onSubmissionAvailabilityChanged(
                            boolean canSubmit
                    ) {

                        boolean restricted =
                                rateLimitController != null
                                        && rateLimitController
                                        .isReportingRestricted();

                        btnAction.setEnabled(
                                currentState == AppState.REPORTING
                                        && canSubmit
                                        && !restricted
                        );
                    }

                    /**
                     * Initiates report submission after manual stopping
                     * or automatic recording completion.
                     *
                     * <p>Prevents overlapping submission requests.
                     */
                    @Override
                    public void onRecordingFinished() {

                        if (currentState == AppState.REPORTING) {

                            submitEmergencyReport();
                        }
                    }
                }
        );

        // Initialize offline distress audio playback.
        rescueBeaconController =
                new RescueBeaconController(this);

        // Initialize radial emergency category selection.
        dragController = new RadialDragController(
                sosButton,
                findViewById(R.id.tvIdleMedical),
                findViewById(R.id.tvIdleFire),
                findViewById(R.id.tvIdleSecurity),
                new RadialDragController.DragListener() {

                    /**
                     * Restores the neutral preview when the SOS
                     * button returns to the center of the drag area.
                     */
                    @Override
                    public void onNeutralZone() {

                        if (currentState == AppState.IDLE) {

                            categoryPreviewActive = false;

                            if (isReportingRestricted()) {

                                refreshRestrictionUi();

                                return;
                            }

                            themeStyler.applyPreviewNeutral();

                            synchronizeBeaconUi();
                        }
                    }

                    /**
                     * Displays a preview of the hovered
                     * emergency category.
                     *
                     * <p>Prevents category previews during
                     * active reporting restrictions.
                     *
                     * @param mode Emergency category being hovered.
                     */
                    @Override
                    public void onModeHovered(SOSMode mode) {

                        if (currentState != AppState.IDLE) {
                            return;
                        }

                        if (isReportingRestricted()) {

                            categoryPreviewActive = false;

                            refreshRestrictionUi();

                            return;
                        }

                        categoryPreviewActive = true;

                        themeStyler.applyPreviewTheme(mode);

                        synchronizeBeaconUi();
                    }

                    /**
                     * Opens the reporting interface when an emergency
                     * category is selected through the drag gesture.
                     *
                     * @param mode Selected emergency category.
                     */
                    @Override
                    public void onModeTriggered(SOSMode mode) {

                        if (currentState == AppState.IDLE) {

                            categoryPreviewActive = false;
                            themeStyler.applyIdleTheme();
                            refreshRestrictionUi();
                            synchronizeBeaconUi();
                            reporterProfileController.checkExistingIncident(mode,
                                    () -> enterReportingState(mode));
                        }
                    }

                    /**
                     * Displays inward waves while the SOS hold timer runs.
                     *
                     * <p>Remains available during reporting restrictions.
                     * Does not activate or deactivate the audio service.
                     */
                    @Override
                    public void onBeaconHoldStarted() {

                        if (currentState == AppState.IDLE
                                && !isFinishing()
                                && !isDestroyed()) {

                            beaconHoldInProgress = true;

                            categoryPreviewActive = false;

                            synchronizeBeaconUi();
                        }
                    }

                    /**
                     * Restores playback feedback when a hold completes
                     * or is canceled by release, movement, or lifecycle changes.
                     */
                    @Override
                    public void onBeaconHoldEnded() {

                        beaconHoldInProgress = false;

                        synchronizeBeaconUi();
                    }

                    /**
                     * Toggles the offline Rescue Beacon when the SOS
                     * button is held for the required duration.
                     *
                     * <p>Remains available during RCMS cooldowns
                     * and reporting suspensions.
                     */
                    @Override
                    public void onRescueBeaconTriggered() {

                        if (currentState == AppState.IDLE
                                && !isFinishing()
                                && !isDestroyed()) {

                            rescueBeaconController.toggle();
                        }
                    }
                }
        );

        // Register gesture and recording button listeners.
        dragController.attach();

        voiceController.attach();
    }

    /**
     * Initializes the Reporter Conduct Management System controller
     * and registers its restriction-related UI event listeners.
     *
     * <p>Restores locally cached reporting restrictions and
     * synchronizes reporter conduct information with Firestore.
     *
     * <p>Coordinates conduct status changes, cooldown updates,
     * blocked reporting attempts, and restoration of reporting access.
     *
     * <p>Preserves Rescue Beacon functionality and incoming notifications.
     */
    private void initializeRateLimitController() {

        rateLimitController =
                new ReportRateLimitController(
                        this,
                        new ReportRateLimitController.Listener() {

                            /**
                             * Updates the interface when locally cached\n                             * reporting restriction information changes.
                             *
                             * @param reportsUsed Accepted report count.
                             */
                            @Override
                            public void onStatusChanged(
                                    int reportsUsed
                            ) {

                                refreshRestrictionUi();
                            }

                            /**
                             * Displays the restricted interface when
                             * reporting access is unavailable.
                             *
                             * @param remainingMillis Remaining duration.
                             * @param fullySuspended True when a full
                             *                       suspension is active.
                             */
                            @Override
                            public void onReportingBlocked(
                                    long remainingMillis,
                                    boolean fullySuspended
                            ) {

                                refreshRestrictionUi();
                            }

                            /**
                             * Updates the locally calculated cooldown timer.
                             *
                             * @param remainingMillis Remaining duration.
                             * @param formattedTime Formatted countdown.
                             */
                            @Override
                            public void onCountdownUpdated(
                                    long remainingMillis,
                                    String formattedTime
                            ) {

                                refreshRestrictionUi();
                            }

                            /**
                             * Restores the normal interface after
                             * restriction synchronization succeeds.
                             */
                            @Override
                            public void onReportingUnlocked() {

                                refreshRestrictionUi();
                            }

                            /**
                             * Records synchronization failures without
                             * displaying unnecessary restriction dialogs.
                             *
                             * @param message Synchronization error.
                             */
                            @Override
                            public void onSynchronizationFailed(
                                    String message
                            ) {

                                Log.w("RCMS", message);

                                refreshRestrictionUi();
                            }
                        }
                );

        // Restore cached restrictions and synchronize with Firestore.
        rateLimitController.initialize();
    }

    /**
     * Determines whether reporting functionality is
     * currently restricted by the RCMS controller.
     *
     * @return True when a cooldown or suspension is active,
     *         or expiration verification remains pending.
     */
    private boolean isReportingRestricted() {

        return rateLimitController != null
                && rateLimitController.isReportingRestricted();
    }

    /**
     * Updates the emergency reporting interface according
     * to the locally cached reporting restriction state.
     *
     * <p>Applies the restricted theme during active cooldowns
     * and suspensions while preserving Rescue Beacon functionality.
     *
     * <p>Updates only the countdown when the restricted theme
     * is already active.
     *
     * <p>Does not interrupt ongoing report submissions
     * or directly perform Firestore operations.
     */
    private void refreshRestrictionUi() {

        // Prevent invalid UI updates.
        if (rateLimitController == null
                || themeStyler == null
                || isFinishing()
                || isDestroyed()) {

            return;
        }

        // Allow ongoing submissions to complete normally.
        if (currentState == AppState.SUBMITTING) {
            return;
        }

        boolean restricted = isReportingRestricted();

        // Category selection also provides access to escalation during restrictions.

        // Close the reporting form if a restriction is discovered.
        if (restricted && currentState == AppState.REPORTING) {

            resetToIdle();

            return;
        }

        // Preserve an unrestricted reporting form.
        if (currentState == AppState.REPORTING) {
            return;
        }

        if (restricted) {

            categoryPreviewActive = false;

            long remainingMillis =
                    rateLimitController
                            .getRemainingCooldownMillis();

            boolean fullySuspended =
                    rateLimitController.isFullySuspended();

            // Apply the restricted appearance only when necessary.
            if (!themeStyler.isReportingRestricted()) {

                themeStyler.applyRestrictedTheme(
                        remainingMillis,
                        fullySuspended
                );

                synchronizeBeaconUi();

            } else {

                // Update only the countdown during active restrictions.
                themeStyler.updateCooldownTimer(
                        remainingMillis,
                        fullySuspended
                );
            }

        } else if (themeStyler.isReportingRestricted()) {

            // Restore the original SOS button and instructions.
            themeStyler.restoreNormalTheme();

            synchronizeBeaconUi();
        }
    }

    /**
     * Transitions the application from the idle interface
     * to the emergency reporting interface.
     *
     * <p>Validates reporting privileges before opening the
     * form or interrupting Rescue Beacon playback.
     *
     * <p>Generates a report ID that remains associated with
     * the current report until submission or cancellation.
     *
     * @param mode Selected emergency category.
     */
    @SuppressLint("SetTextI18n")
    private void enterReportingState(SOSMode mode) {

        // Validate reporting privileges before opening the form.
        if (rateLimitController == null
                || !rateLimitController.canOpenReportingForm()) {

            categoryPreviewActive = false;

            themeStyler.applyIdleTheme();

            refreshRestrictionUi();

            synchronizeBeaconUi();

            return;
        }

        // Stop distress audio before allowing microphone recording.
        rescueBeaconController.stop();

        activeMode = mode;

        currentState = AppState.REPORTING;

        beaconHoldInProgress = false;

        categoryPreviewActive = false;

        synchronizeBeaconUi();

        // Generate one document ID for report metadata and audio.
        currentReportId =
                reportRepository.generateReportId();

        // Replace the draggable SOS interface with the reporting form.
        layoutDraggableSOS.setVisibility(View.GONE);

        layoutReportingForm.setVisibility(View.VISIBLE);

        btnAction.setVisibility(View.VISIBLE);

        // Require a voice recording before permitting submission.
        btnAction.setEnabled(false);

        recordButton.setEnabled(true);

        // Apply the selected emergency category theme.
        themeStyler.applyReportingTheme(mode);
    }

    /**
     * Configures the Send report button to initiate submission.
     *
     * <p>Submission is permitted only while the application
     * is in the REPORTING state and sufficient audio is available.
     */
    private void setupActionButton() {

        btnAction.setOnClickListener(v -> {

            // Validate application state and recording availability.
            if (currentState == AppState.REPORTING
                    && voiceController.canSubmitReport()) {

                submitEmergencyReport();
            }
        });
    }

    /**
     * Starts the submission delay timer.
     *
     * <p>Removes previously scheduled timeout callbacks
     * before scheduling a new one.
     */
    private void startSubmissionTimeout() {

        cancelSubmissionTimeout();

        submissionHandler.postDelayed(
                submissionTimeoutRunnable,
                SUBMISSION_TIMEOUT_MS
        );
    }

    /**
     * Removes the pending submission timeout callback.
     *
     * <p>Called when submission succeeds, fails, the application
     * returns to idle, or the activity is destroyed.
     *
     * <p>Does not cancel the underlying Firestore submission.
     */
    private void cancelSubmissionTimeout() {

        submissionHandler.removeCallbacks(
                submissionTimeoutRunnable
        );
    }

    /**
     * Validates and submits the current emergency report
     * together with its recorded voice message.
     *
     * <p>Revalidates reporting privileges before initiating
     * database operations.
     *
     * <p>Requires sufficient recording duration or a valid
     * completed audio file before initiating submission.
     *
     * <p>Prevents overlapping submissions, manages loading feedback,
     * and delegates database operations to ReportRepository.
     */
    private void submitEmergencyReport() {

        // Reject submission attempts outside the reporting state.
        if (currentState != AppState.REPORTING) {
            return;
        }

        // Revalidate reporting privileges before database operations.
        if (rateLimitController == null
                || !rateLimitController.canSubmitReport()) {

            refreshRestrictionUi();

            return;
        }

        // Ensure sufficient audio is available before submission.
        if (!voiceController.canSubmitReport()) {
            return;
        }

        // Ensure the emergency category and report ID are available.
        if (activeMode == null || currentReportId == null) {

            Toast.makeText(
                    this,
                    "Invalid emergency report.",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        // Change state before finishing the recording to prevent
        // overlapping submission requests.
        currentState = AppState.SUBMITTING;

        btnAction.setEnabled(false);

        recordButton.setEnabled(false);

        // Finalize recording if Send is pressed manually.
        if (voiceController.isRecording()) {

            voiceController.finishRecording();
        }

        // Ensure a valid voice recording exists before submission.
        if (!voiceController.hasRecordedAudio()) {

            currentState = AppState.REPORTING;

            btnAction.setEnabled(
                    voiceController.canSubmitReport()
            );

            recordButton.setEnabled(true);

            Toast.makeText(
                    this,
                    "Please record a valid voice message.",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        // Prevent recording changes while submission is in progress.
        recordButton.setEnabled(false);

        // Display loading feedback and monitor submission duration.
        submissionDialog.showSpinnerOnly();

        startSubmissionTimeout();

        // Delegate atomic report submission to the repository.
        reportRepository.submitReport(
                currentReportId,
                activeMode,
                voiceController.getAudioFile(),
                new ReportRepository.ReportCallback() {

                    /**
                     * Handles successful server confirmation
                     * of the report submission transaction.
                     *
                     * @param reportId Identifier of the submitted report.
                     */
                    @Override
                    public void onSuccess(String reportId) {

                        if (isFinishing() || isDestroyed()) {
                            return;
                        }

                        handleSubmissionSuccess();
                    }

                    /**
                     * Handles validation or database submission errors.
                     *
                     * @param message Error message displayed to the reporter.
                     */
                    @Override
                    public void onFailure(String message) {

                        if (isFinishing() || isDestroyed()) {
                            return;
                        }

                        handleSubmissionFailure(message);
                    }
                }
        );
    }

    /**
     * Handles successful emergency report submission.
     *
     * <p>Cancels the delay timer, dismisses loading feedback,
     * and refreshes locally cached reporting restrictions.
     *
     * <p>Applies any newly imposed cooldown or suspension
     * behind the SOS confirmation dialog.
     *
     * <p>Returns to the idle interface when the confirmation
     * dialog is dismissed.
     */
    private void handleSubmissionSuccess() {

        cancelSubmissionTimeout();

        submissionDialog.dismiss();

        currentState = AppState.CONFIRMATION;

        // Restore the default theme when appropriate.
        themeStyler.applyIdleTheme();

        layoutReportingForm.setVisibility(View.GONE);

        btnAction.setVisibility(View.GONE);

        layoutDraggableSOS.setVisibility(View.VISIBLE);

        // Immediately display any newly imposed reporting restriction.
        if (rateLimitController != null) {

            rateLimitController.refreshLocalState();

            refreshRestrictionUi();
        }

        // Display confirmation after successful database submission.
        confirmationDialog.show();
    }

    /**
     * Handles unsuccessful emergency report submission.
     *
     * <p>Checks whether the failure resulted from a newly
     * discovered reporting restriction.
     *
     * <p>Returns to the restricted SOS interface when
     * reporting access is unavailable.
     *
     * <p>Otherwise, preserves the original report ID and
     * recorded audio for another submission attempt.
     *
     * @param message Error message returned by the repository.
     */
    private void handleSubmissionFailure(String message) {

        cancelSubmissionTimeout();

        submissionDialog.dismiss();

        // Restore the reporting state before checking restrictions.
        currentState = AppState.REPORTING;

        if (rateLimitController != null) {

            rateLimitController.refreshLocalState();

            // A restriction callback may already have restored idle.
            if (currentState != AppState.REPORTING) {
                return;
            }

            if (isReportingRestricted()) {

                resetToIdle();

                return;
            }
        }

        // Preserve the existing recording for manual retry.
        btnAction.setEnabled(
                voiceController.canSubmitReport()
        );

        recordButton.setEnabled(true);

        // Display ordinary submission errors.
        Toast.makeText(
                this,
                message,
                Toast.LENGTH_LONG
        ).show();
    }

    /**
     * Configures Back button behavior according to
     * the current application state.
     *
     * <p>Prevents accidental navigation during report submission
     * and allows cancellation of an unfinished report.
     */
    private void setupBackNavigation() {

        getOnBackPressedDispatcher().addCallback(
                this,
                new OnBackPressedCallback(true) {

                    /**
                     * Handles Back navigation based on whether the
                     * application is submitting, reporting, or idle.
                     */
                    @Override
                    public void handleOnBackPressed() {

                        // Block navigation while submission is pending.
                        if (currentState == AppState.SUBMITTING) {
                            return;
                        }

                        if (currentState != AppState.IDLE) {

                            // Cancel the current reporting interface.
                            resetToIdle();

                        } else {

                            // Delegate to Android's default Back navigation.
                            setEnabled(false);

                            getOnBackPressedDispatcher()
                                    .onBackPressed();
                        }
                    }
                }
        );
    }

    /**
     * Restores the application to its idle state.
     *
     * <p>Clears the selected emergency category and report ID,
     * resets the recording controller, and displays the
     * draggable SOS interface.
     *
     * <p>Restores either the normal or restricted theme
     * according to the current reporting restriction state.
     *
     * <p>Preserves independently running Rescue Beacon playback.
     */
    private void resetToIdle() {

        cancelSubmissionTimeout();

        currentState = AppState.IDLE;

        beaconHoldInProgress = false;

        categoryPreviewActive = false;

        activeMode = null;

        // Clear the previous report ID.
        currentReportId = null;

        // Release recording resources and remove temporary audio.
        voiceController.reset();

        themeStyler.applyIdleTheme();

        // Require a new recording before permitting submission.
        btnAction.setEnabled(false);

        recordButton.setEnabled(true);

        btnAction.setVisibility(View.GONE);

        layoutReportingForm.setVisibility(View.GONE);

        layoutDraggableSOS.setVisibility(View.VISIBLE);

        // Restore locally cached reporting restrictions.
        if (rateLimitController != null) {

            rateLimitController.refreshLocalState();

            refreshRestrictionUi();
        }

        // Restore the appropriate Rescue Beacon visual feedback.
        synchronizeBeaconUi();
    }

    /**
     * Synchronizes the SOS interface with the current Rescue
     * Beacon state and RCMS reporting restrictions.
     *
     * <p>Preserves activation and playback animations during
     * reporting cooldowns and suspensions.
     *
     * <p>Prioritizes the restriction countdown over ordinary
     * Rescue Beacon header messages.
     *
     * <p>Preserves emergency category preview instructions
     * when reporting access is available.
     *
     * <p>Does not start or stop distress audio playback.
     */
    @SuppressLint("SetTextI18n")
    private void synchronizeBeaconUi() {

        // Ensure the required visual components are available.
        if (rescueBeaconWaveView == null
                || rescueBeaconController == null
                || isFinishing()
                || isDestroyed()) {

            return;
        }

        if (reporterProfileShortcut != null) {
            boolean available = canOpenIdleShortcuts();
            int visibility = available ? View.VISIBLE : View.INVISIBLE;
            reporterProfileShortcut.setVisibility(visibility);
            emergencyHotlinesShortcut.setVisibility(visibility);
            if (!available) {
                reporterProfileController.dismiss();
                emergencyHotlinesController.dismiss();
            }
        }

        RescueBeaconService.BeaconState state = rescueBeaconController.getCurrentState();
        boolean idle = currentState == AppState.IDLE;
        boolean restricted = isReportingRestricted();
        boolean beaconActive = state != RescueBeaconService.BeaconState.INACTIVE;
        boolean showIdleGuidance = idle && !categoryPreviewActive && !beaconHoldInProgress
                && !beaconActive && !restricted;
        for (View label : idleGuidance) {
            label.setVisibility(showIdleGuidance ? View.VISIBLE : View.INVISIBLE);
        }
        boolean showStatusHeader = idle && (restricted || categoryPreviewActive || beaconActive);
        beaconHeader.setVisibility(showStatusHeader ? View.VISIBLE : View.INVISIBLE);

        // Display Rescue Beacon animations only in the idle interface.
        if (currentState != AppState.IDLE) {

            rescueBeaconWaveView.stopAnimation();

            return;
        }

        // Preserve hold and playback animation behavior.
        if (beaconHoldInProgress) {

            rescueBeaconWaveView.startActivationAnimation();

        } else if (categoryPreviewActive) {

            rescueBeaconWaveView.stopAnimation();

        } else if (state == RescueBeaconService.BeaconState.PLAYING) {

            rescueBeaconWaveView.startAnimation();

        } else {

            rescueBeaconWaveView.stopAnimation();
        }

        // Preserve the RCMS countdown during reporting restrictions.
        if (restricted) {

            themeStyler.updateCooldownTimer(
                    rateLimitController.getRemainingCooldownMillis(),
                    rateLimitController.isFullySuspended()
            );

            return;
        }

        // Preserve emergency category instructions during a drag.
        if (categoryPreviewActive) {
            return;
        }

        if (beaconActive) {
            beaconHeader.setText("RESCUE BEACON ACTIVE");
        }
    }

    /**
     * Requests notification permission once on Android 13 and later.
     *
     * <p>Denial does not prevent the user from controlling
     * the Rescue Beacon in-app.
     *
     * <p>Notification access remains independent of
     * reporting restrictions.
     */
    private void requestBeaconNotificationPermission() {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
        ) != PackageManager.PERMISSION_GRANTED) {

            android.content.SharedPreferences preferences =
                    getSharedPreferences(
                            "rescue_beacon_permissions",
                            MODE_PRIVATE
                    );

            if (!preferences.getBoolean(
                    "notification_requested",
                    false
            )) {

                preferences.edit()
                        .putBoolean(
                                "notification_requested",
                                true
                        )
                        .apply();

                notificationPermissionLauncher.launch(
                        Manifest.permission.POST_NOTIFICATIONS
                );
            }
        }
    }

    /**
     * Registers the private Rescue Beacon state receiver
     * and restores current visual feedback.
     */
    @Override
    protected void onStart() {

        super.onStart();

        if (!beaconReceiverRegistered) {

            ContextCompat.registerReceiver(
                    this,
                    beaconStateReceiver,
                    new IntentFilter(
                            RescueBeaconService.ACTION_STATE_CHANGED
                    ),
                    ContextCompat.RECEIVER_NOT_EXPORTED
            );

            beaconReceiverRegistered = true;
        }

        synchronizeBeaconUi();
    }

    /**
     * Restores visual feedback and locally cached reporting
     * restrictions after returning to the application.
     *
     * <p>Retries synchronization when cached restriction
     * information is unavailable or expiration verification
     * remains pending.
     */
    @Override
    protected void onResume() {

        super.onResume();

        if (rateLimitController != null) {

            // Restore the locally calculated restriction state.
            rateLimitController.refreshLocalState();

            // Retry synchronization only when necessary.
            if (!rateLimitController.hasCachedStatus()
                    || rateLimitController.isAwaitingVerification()) {

                rateLimitController.synchronize();
            }

            refreshRestrictionUi();
        }

        synchronizeBeaconUi();
    }

    /**
     * Releases visible Rescue Beacon UI resources without
     * interrupting background distress audio playback.
     */
    @Override
    protected void onStop() {

        reporterProfileController.dismiss();
        emergencyHotlinesController.dismiss();

        if (beaconReceiverRegistered) {

            unregisterReceiver(beaconStateReceiver);

            beaconReceiverRegistered = false;
        }

        if (rescueBeaconWaveView != null) {

            rescueBeaconWaveView.stopAnimation();
        }

        super.onStop();
    }

    /**
     * Cancels unfinished SOS gestures when the activity loses focus.
     *
     * <p>Does not stop an active Rescue Beacon because playback
     * must continue when the screen is locked or the application
     * is backgrounded.
     */
    @Override
    protected void onPause() {

        if (dragController != null) {

            dragController.cancelCurrentGesture();
        }

        beaconHoldInProgress = false;

        categoryPreviewActive = false;

        super.onPause();
    }

    /**
     * Releases activity-owned resources before destruction.
     *
     * <p>Removes pending timeout and cooldown callbacks,
     * dismisses dialogs, and resets the voice recording controller.
     *
     * <p>Does not cancel an ongoing Firestore transaction
     * or stop the independently running Rescue Beacon service.
     */
    @Override
    protected void onDestroy() {

        if (reporterProfileController != null) {
            reporterProfileController.dismiss();
        }

        if (emergencyHotlinesController != null) {
            emergencyHotlinesController.dismiss();
        }

        // Release RCMS resources before other controller cleanup.
        if (rateLimitController != null) {

            rateLimitController.release();

            rateLimitController = null;
        }

        if (dragController != null) {

            dragController.cancelCurrentGesture();
        }

        cancelSubmissionTimeout();

        if (submissionDialog != null) {

            submissionDialog.dismiss();
        }

        if (voiceController != null) {

            voiceController.reset();
        }

        if (confirmationDialog != null) {

            confirmationDialog.dismiss();
        }

        super.onDestroy();
    }
}
