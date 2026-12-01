package com.safesasti.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.util.Log;
import com.google.firebase.messaging.FirebaseMessaging;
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
import androidx.appcompat.app.AppCompatActivity;

import com.safesasti.app.audio.RescueBeaconController;
import com.safesasti.app.audio.RescueBeaconService;
import com.safesasti.app.ui.RescueBeaconWaveView;
import com.safesasti.app.audio.VoiceRecorderController;
import com.safesasti.app.data.ReportRepository;
import com.safesasti.app.model.AppState;
import com.safesasti.app.model.SOSMode;
import com.safesasti.app.ui.RadialDragController;
import com.safesasti.app.ui.SOSConfirmationDialogController;
import com.safesasti.app.ui.SOSThemeStyler;
import com.safesasti.app.ui.VerificationDialogController;
import com.safesasti.app.ui.AudioWaveformView;
import com.safesasti.app.data.UserSessionManager;
import com.safesasti.app.messaging.NotificationTopicManager;

/**
 * Main activity responsible for managing the emergency reporting interface.
 *
 * Coordinates emergency category selection, voice recording, report
 * submission, submission delay handling, confirmation dialogs,
 * Rescue Beacon activation, and application state transitions.
 *
 * Delegates specialized operations to controllers and repositories
 * to separate UI management from recording and database operations.
 */
public class MainActivity extends AppCompatActivity {

    // Minimum drag distance required to select an emergency category.
    private static final float DRAG_THRESHOLD = 150f;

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

    // Visual feedback and existing header for the Rescue Beacon.
    private RescueBeaconWaveView rescueBeaconWaveView;
    private TextView beaconHeader;
    private boolean beaconReceiverRegistered;

    // Gives hold feedback priority over service playback animations.
    private boolean beaconHoldInProgress;

    // Preserves category preview instructions during playback broadcasts.
    private boolean categoryPreviewActive;

    /** Receives service state changes while the activity is visible. */
    private final BroadcastReceiver beaconStateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (RescueBeaconService.ACTION_STATE_CHANGED.equals(intent.getAction())) {
                synchronizeBeaconUi();
            }
        }
    };

    /** Requests optional notification access without blocking offline playback. */
    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(),
                    granted -> { /* In-app toggle remains available if denied. */ });
    private VoiceRecorderController voiceController;
    private SOSConfirmationDialogController confirmationDialog;

    // Components responsible for report submission and loading feedback.
    private ReportRepository reportRepository;
    private VerificationDialogController submissionDialog;

    // Retains the same report ID throughout submission retries.
    private String currentReportId;

    // Tracks the selected emergency category and current application state.
    private SOSMode activeMode = null;
    private AppState currentState = AppState.IDLE;

    // Executes submission timeout callbacks on the main UI thread.
    private final Handler submissionHandler =
            new Handler(Looper.getMainLooper());

    /**
     * Displays a warning when report submission exceeds the
     * configured timeout threshold.
     *
     * This warning does not cancel the pending Firestore operation
     * or initiate another submission.
     */
    private final Runnable submissionTimeoutRunnable = () -> {

        // Prevent UI updates when the activity is being destroyed.
        if (isFinishing() || isDestroyed()) {
            return;
        }

        // Display the warning only while submission is still pending.
        if (currentState == AppState.SUBMITTING
                && submissionDialog != null) {

            submissionDialog.showSubmissionDelayed();
        }
    };

    /**
     * Registers the current installation with Firebase Cloud
     * Messaging and synchronizes institutional notification topics.
     */
    private void registerFcm() {

        Log.e("FCM", "registerFcm() called");

        FirebaseMessaging.getInstance()
                .register()
                .addOnCompleteListener(task -> {

                    if (!task.isSuccessful()) {
                        Log.e("FCM",
                                "FCM registration failed.",
                                task.getException());
                        return;
                    }

                    Log.e("FCM", "FCM registration successful.");

                    // Retrieve the authenticated user's local session.
                    UserSessionManager sessionManager =
                            new UserSessionManager(getApplicationContext());

                    String role = sessionManager.getUserRole();

                    Log.e("FCM", "Retrieved user role: " + role);

                    // Synchronize topics based on the stored role.
                    if (role != null && !role.trim().isEmpty()) {

                        NotificationTopicManager.synchronizeTopics(role);

                    } else {

                        NotificationTopicManager.unsubscribeAll();

                        Log.e("FCM", "No valid user role found.");
                    }
                });
    }

    /**
     * Initializes the main activity, reporting components,
     * UI controllers, and navigation behavior.
     *
     * @param savedInstanceState Previously saved activity state, if available.
     */
    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Log.e("SafeFCM", "MainActivity onCreate executed");

        // Initialize the report repository and submission dialog.
        reportRepository = new ReportRepository();
        submissionDialog = new VerificationDialogController(this);

        bindAndInitializeControllers();
        setupActionButton();
        setupBackNavigation();

        // Display the default SOS interface.
        resetToIdle();

        // Request notification permission.
        requestBeaconNotificationPermission();

        // Register the device with Firebase Cloud Messaging.
        registerFcm();
    }

    /**
     * Binds XML layout components to Java references and initializes
     * the controllers responsible for emergency category selection,
     * theme management, voice recording, and confirmation dialogs.
     */
    @SuppressLint("UseCompatTextViewDrawableApis")
    private void bindAndInitializeControllers() {

        layoutDraggableSOS = findViewById(R.id.layoutDraggableSOS);
        layoutReportingForm = findViewById(R.id.layoutReportingForm);
        btnAction = findViewById(R.id.btnAction);

        // Return to the idle state whenever the confirmation dialog dismisses.
        confirmationDialog = new SOSConfirmationDialogController(
                this,
                CONFIRMATION_TIMEOUT_MS,
                this::resetToIdle
        );

        RelativeLayout rootLayout = findViewById(R.id.rootLayout);
        TextView headerHint = findViewById(R.id.tvHeaderTitle);
        beaconHeader = headerHint;
        rescueBeaconWaveView = findViewById(R.id.viewRescueBeaconWave);
        TextView emergencyCategory = findViewById(R.id.tvEmergencyCategory);
        TextView recordStatus = findViewById(R.id.tvRecordStatus);

        // Bind the elapsed recording timer and live audio waveform.
        TextView recordingTimer = findViewById(R.id.tvRecordingTimer);
        AudioWaveformView audioWaveform = findViewById(R.id.viewAudioWaveform);

        recordButton = findViewById(R.id.btnRecord);

        // Configure the reusable back button for the dark reporting interface.
        TextView btnBack = findViewById(R.id.btnBack);

        btnBack.setTextColor(Color.WHITE);

        btnBack.setCompoundDrawableTintList(
                ColorStateList.valueOf(Color.WHITE)
        );

        // Reuse the existing system Back navigation behavior.
        btnBack.setOnClickListener(
                v -> getOnBackPressedDispatcher().onBackPressed()
        );

        // Initialize the controller responsible for emergency category themes.
        themeStyler = new SOSThemeStyler(
                rootLayout,
                headerHint,
                btnAction,
                emergencyCategory,
                recordButton,
                audioWaveform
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
                     * the current recording submission availability.
                     *
                     * @param canSubmit True when audio is ready for submission.
                     */
                    @Override
                    public void onSubmissionAvailabilityChanged(boolean canSubmit) {

                        // Prevent recording callbacks from enabling submission
                        // outside the reporting state.
                        btnAction.setEnabled(
                                currentState == AppState.REPORTING
                                        && canSubmit
                        );
                    }

                    /**
                     * Initiates report submission after manual stopping
                     * or automatic recording completion.
                     *
                     * Prevents overlapping submission requests.
                     */
                    @Override
                    public void onRecordingFinished() {

                        if (currentState == AppState.REPORTING) {

                            submitEmergencyReport();
                        }
                    }
                }
        );

        // Initialize the controller for offline distress audio playback.
        rescueBeaconController = new RescueBeaconController(this);

        TextView sosButton = findViewById(R.id.btnSos);

        // Initialize the radial drag gesture for emergency category selection.
        dragController = new RadialDragController(
                sosButton,
                DRAG_THRESHOLD,
                new RadialDragController.DragListener() {

                    /**
                     * Restores the neutral preview when the SOS button
                     * returns to the center of the drag area.
                     */
                    @Override
                    public void onNeutralZone() {

                        if (currentState == AppState.IDLE) {
                            categoryPreviewActive = false;
                            themeStyler.applyPreviewNeutral();
                            synchronizeBeaconUi();
                        }
                    }

                    /**
                     * Displays a preview of the hovered emergency category.
                     *
                     * @param mode Emergency category currently being hovered.
                     */
                    @Override
                    public void onModeHovered(SOSMode mode) {

                        if (currentState == AppState.IDLE) {
                            categoryPreviewActive = true;
                            themeStyler.applyPreviewTheme(mode);
                            synchronizeBeaconUi();
                        }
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
                            enterReportingState(mode);
                        }
                    }

                    /**
                     * Displays inward waves while the SOS hold timer runs.
                     * Does not activate or deactivate the audio service.
                     */
                    @Override
                    public void onBeaconHoldStarted() {
                        if (currentState == AppState.IDLE
                                && !isFinishing() && !isDestroyed()) {
                            beaconHoldInProgress = true;
                            categoryPreviewActive = false;
                            synchronizeBeaconUi();
                        }
                    }

                    /**
                     * Restores playback feedback when a hold completes
                     * or is canceled by release, movement or lifecycle changes.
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
                     * Activation is restricted to the idle interface
                     * to avoid interfering with report submission.
                     */
                    @Override
                    public void onRescueBeaconTriggered() {

                        if (currentState == AppState.IDLE
                                && !isFinishing() && !isDestroyed()) {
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
     * Transitions the application from the idle interface
     * to the emergency reporting interface.
     *
     * Generates a report ID that remains associated with the
     * current emergency report until submission or cancellation.
     *
     * @param mode Selected emergency category.
     */
    @SuppressLint("SetTextI18n")
    private void enterReportingState(SOSMode mode) {

        // Stop distress audio before allowing microphone recording.
        rescueBeaconController.stop();

        activeMode = mode;
        currentState = AppState.REPORTING;
        beaconHoldInProgress = false;
        categoryPreviewActive = false;
        synchronizeBeaconUi();

        // Generate one document ID for both report metadata and audio.
        currentReportId = reportRepository.generateReportId();

        // Replace the draggable SOS interface with the reporting form.
        layoutDraggableSOS.setVisibility(View.GONE);
        layoutReportingForm.setVisibility(View.VISIBLE);
        btnAction.setVisibility(View.VISIBLE);

        // Require a voice recording before permitting report submission.
        btnAction.setEnabled(false);
        recordButton.setEnabled(true);

        // Apply the theme associated with the selected emergency category.
        themeStyler.applyReportingTheme(mode);
    }

    /**
     * Configures the Send report button to initiate submission.
     *
     * Submission is permitted only while the application is
     * in the REPORTING state and sufficient audio is available.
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
     * Removes any previously scheduled timeout callback before
     * scheduling a new one to prevent overlapping warnings.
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
     * Called when submission succeeds, fails, the application
     * returns to idle, or the activity is destroyed.
     *
     * Does not cancel the underlying Firestore submission.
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
     * Requires sufficient recording duration or a valid
     * completed audio file before initiating submission.
     *
     * Prevents overlapping submissions, manages loading feedback,
     * and delegates database operations to ReportRepository.
     */
    private void submitEmergencyReport() {

        // Reject submission attempts outside the reporting state.
        if (currentState != AppState.REPORTING) {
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

        // Finalize the recording if Send is pressed manually.
        if (voiceController.isRecording()) {
            voiceController.finishRecording();
        }

        // Ensure a valid voice recording exists before submission.
        if (!voiceController.hasRecordedAudio()) {

            currentState = AppState.REPORTING;

            // Restore button availability according to recording state.
            btnAction.setEnabled(voiceController.canSubmitReport());
            recordButton.setEnabled(true);

            Toast.makeText(
                    this,
                    "Please record a valid voice message.",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        // Prevent recording changes while submission is in progress.
        // Recording finalization may have restored button interaction.
        recordButton.setEnabled(false);

        // Display loading feedback and monitor submission duration.
        submissionDialog.showSpinnerOnly();
        startSubmissionTimeout();

        // Delegate report and audio submission to the repository.
        reportRepository.submitReport(
                currentReportId,
                activeMode,
                voiceController.getAudioFile(),
                new ReportRepository.ReportCallback() {

                    /**
                     * Handles successful server confirmation
                     * of the report and audio batch.
                     *
                     * @param reportId Identifier of the submitted report.
                     */
                    @Override
                    public void onSuccess(String reportId) {

                        // Ignore UI callbacks after activity destruction.
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }

                        handleSubmissionSuccess();
                    }

                    /**
                     * Handles validation or database submission errors.
                     *
                     * @param message Error message to display to the reporter.
                     */
                    @Override
                    public void onFailure(String message) {

                        // Ignore UI callbacks after activity destruction.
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
     * Cancels the delay timer, dismisses the loading dialog,
     * and displays the SOS confirmation dialog.
     *
     * The application returns to the idle state when the
     * confirmation dialog is dismissed.
     */
    private void handleSubmissionSuccess() {

        cancelSubmissionTimeout();

        submissionDialog.dismiss();

        currentState = AppState.CONFIRMATION;

        // Restore the default visual theme behind the confirmation dialog.
        themeStyler.applyIdleTheme();

        layoutReportingForm.setVisibility(View.GONE);
        btnAction.setVisibility(View.GONE);
        layoutDraggableSOS.setVisibility(View.VISIBLE);

        // Display confirmation only after successful database submission.
        confirmationDialog.show();
    }

    /**
     * Handles unsuccessful emergency report submission.
     *
     * Restores the reporting interface while retaining the
     * original report ID and recorded audio for another attempt.
     *
     * Enables submission only when a valid recording
     * remains available.
     *
     * @param message Error message returned by the repository.
     */
    private void handleSubmissionFailure(String message) {

        cancelSubmissionTimeout();

        submissionDialog.dismiss();

        // Preserve the current report and recording for manual retry.
        currentState = AppState.REPORTING;

        // Allow submission retry only when valid audio remains available.
        btnAction.setEnabled(voiceController.canSubmitReport());

        // Allow another recording if the user chooses to replace the audio.
        recordButton.setEnabled(true);

        Toast.makeText(
                this,
                message,
                Toast.LENGTH_LONG
        ).show();
    }

    /**
     * Configures Back button behavior according to the
     * current application state.
     *
     * Prevents accidental navigation during report submission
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

                        // Block activity navigation while submission is pending.
                        if (currentState == AppState.SUBMITTING) {
                            return;
                        }

                        if (currentState != AppState.IDLE) {

                            // Cancel the current reporting interface.
                            resetToIdle();

                        } else {

                            // Disable this callback before delegating
                            // to Android's default Back navigation.
                            setEnabled(false);

                            getOnBackPressedDispatcher()
                                    .onBackPressed();
                        }
                    }
                }
        );
    }

    /**
     * Restores the application to its default idle state.
     *
     * Clears the selected emergency category and report ID,
     * resets the recording controller, restores the default theme,
     * and displays the draggable SOS interface.
     *
     * Disables report submission until a new voice recording
     * becomes available.
     */
    private void resetToIdle() {

        cancelSubmissionTimeout();

        currentState = AppState.IDLE;
        beaconHoldInProgress = false;
        categoryPreviewActive = false;
        activeMode = null;

        // Clear the previous report ID before starting another report.
        currentReportId = null;

        // Release recording resources and remove the temporary audio file.
        voiceController.reset();

        themeStyler.applyIdleTheme();

        // Require a new recording before permitting another submission.
        btnAction.setEnabled(false);
        recordButton.setEnabled(true);

        btnAction.setVisibility(View.GONE);
        layoutReportingForm.setVisibility(View.GONE);
        layoutDraggableSOS.setVisibility(View.VISIBLE);
        synchronizeBeaconUi();
    }

    /**
     * Synchronizes the existing SOS interface with the confirmed service state.
     * Hold feedback takes priority over playback waves. Category previews
     * retain their instructions and hide waves while the button is displaced.
     * Silent intervals retain the active header but suspend playback waves.
     * Does not start or stop audio playback.
     */
    private void synchronizeBeaconUi() {
        if (rescueBeaconWaveView == null || rescueBeaconController == null
                || isFinishing() || isDestroyed()) {
            return;
        }

        if (currentState != AppState.IDLE) {
            rescueBeaconWaveView.stopAnimation();
            return;
        }

        RescueBeaconService.BeaconState state = rescueBeaconController.getCurrentState();
        if (beaconHoldInProgress) {
            rescueBeaconWaveView.startActivationAnimation();
        } else if (categoryPreviewActive) {
            rescueBeaconWaveView.stopAnimation();
        } else if (state == RescueBeaconService.BeaconState.PLAYING) {
            rescueBeaconWaveView.startAnimation();
        } else {
            rescueBeaconWaveView.stopAnimation();
        }

        // Do not overwrite emergency category instructions during a drag.
        if (categoryPreviewActive) {
            return;
        }

        if (state != RescueBeaconService.BeaconState.INACTIVE) {
            beaconHeader.setText("RESCUE BEACON ACTIVE");
        } else {
            beaconHeader.setText("SWIPE RED BUTTON\n◄ MEDICAL  |  ▲ FIRE  |  SECURITY ►");
        }
    }

    /**
     * Requests notification permission once on Android 13 and later.
     * Denial does not prevent the user from controlling the beacon in-app.
     */
    private void requestBeaconNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            android.content.SharedPreferences preferences =
                    getSharedPreferences("rescue_beacon_permissions", MODE_PRIVATE);
            if (!preferences.getBoolean("notification_requested", false)) {
                preferences.edit().putBoolean("notification_requested", true).apply();
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }

    /** Registers the private state receiver and restores current visual feedback. */
    @Override
    protected void onStart() {
        super.onStart();
        if (!beaconReceiverRegistered) {
            ContextCompat.registerReceiver(this, beaconStateReceiver,
                    new IntentFilter(RescueBeaconService.ACTION_STATE_CHANGED),
                    ContextCompat.RECEIVER_NOT_EXPORTED);
            beaconReceiverRegistered = true;
        }
        synchronizeBeaconUi();
    }

    /** Restores feedback after returning from another window or the lock screen. */
    @Override
    protected void onResume() {
        super.onResume();
        synchronizeBeaconUi();
    }

    /** Releases visible UI resources without interrupting background audio. */
    @Override
    protected void onStop() {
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
     * Does not stop an active Rescue Beacon because playback must
     * continue when the screen is locked or the app is backgrounded.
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
     * Removes pending timeout callbacks, dismisses dialogs,
     * and resets the voice recording controller to prevent
     * unnecessary resource retention.
     *
     * Does not cancel an already queued Firestore batch
     * or stop the independently running Rescue Beacon service.
     */
    @Override
    protected void onDestroy() {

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
