package com.safesasti.app;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

import com.safesasti.app.audio.VoiceRecorderController;
import com.safesasti.app.data.ReportRepository;
import com.safesasti.app.model.AppState;
import com.safesasti.app.model.SOSMode;
import com.safesasti.app.ui.RadialDragController;
import com.safesasti.app.ui.SOSConfirmationDialogController;
import com.safesasti.app.ui.SOSThemeStyler;
import com.safesasti.app.ui.VerificationDialogController;

public class MainActivity extends AppCompatActivity {

    private static final float DRAG_THRESHOLD = 150f;
    private static final long CONFIRMATION_TIMEOUT_MS = 5000L;

    private RelativeLayout layoutDraggableSOS;
    private LinearLayout layoutReportingForm;
    private Button btnAction;

    // NEW: Reference to recording button
    private ImageButton recordButton;

    private SOSThemeStyler themeStyler;
    private VoiceRecorderController voiceController;
    private SOSConfirmationDialogController confirmationDialog;

    // NEW: Report submission components
    private ReportRepository reportRepository;
    private VerificationDialogController submissionDialog;

    // NEW: Retain report ID during submission retries
    private String currentReportId;

    private SOSMode activeMode = null;
    private AppState currentState = AppState.IDLE;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // NEW: Initialize reporting components
        reportRepository = new ReportRepository();
        submissionDialog = new VerificationDialogController(this);

        bindAndInitializeControllers();
        setupActionButton();
        setupBackNavigation();
        resetToIdle();
    }

    private void bindAndInitializeControllers() {

        layoutDraggableSOS = findViewById(R.id.layoutDraggableSOS);
        layoutReportingForm = findViewById(R.id.layoutReportingForm);
        btnAction = findViewById(R.id.btnAction);

        confirmationDialog = new SOSConfirmationDialogController(
                this,
                CONFIRMATION_TIMEOUT_MS,
                this::resetToIdle
        );

        RelativeLayout rootLayout = findViewById(R.id.rootLayout);
        TextView headerHint = findViewById(R.id.tvHeaderTitle);

        themeStyler = new SOSThemeStyler(
                rootLayout,
                headerHint,
                btnAction
        );

        // MODIFIED: Use class-level recording button
        recordButton = findViewById(R.id.btnRecord);

        TextView recordStatus = findViewById(R.id.tvRecordStatus);

        voiceController = new VoiceRecorderController(
                recordButton,
                recordStatus,
                15_000,
                () -> {
                    if (currentState == AppState.REPORTING) {
                        btnAction.performClick();
                    }
                }
        );

        TextView sosButton = findViewById(R.id.btnSos);

        RadialDragController dragController = new RadialDragController(
                sosButton,
                DRAG_THRESHOLD,
                new RadialDragController.DragListener() {

                    @Override
                    public void onNeutralZone() {
                        if (currentState == AppState.IDLE) {
                            themeStyler.applyPreviewNeutral();
                        }
                    }

                    @Override
                    public void onModeHovered(SOSMode mode) {
                        if (currentState == AppState.IDLE) {
                            themeStyler.applyPreviewTheme(mode);
                        }
                    }

                    @Override
                    public void onModeTriggered(SOSMode mode) {
                        if (currentState == AppState.IDLE) {
                            enterReportingState(mode);
                        }
                    }
                }
        );

        dragController.attach();
        voiceController.attach();
    }

    @SuppressLint("SetTextI18n")
    private void enterReportingState(SOSMode mode) {

        activeMode = mode;
        currentState = AppState.REPORTING;

        // NEW: Generate one ID for this emergency report
        currentReportId = reportRepository.generateReportId();

        layoutDraggableSOS.setVisibility(View.GONE);
        layoutReportingForm.setVisibility(View.VISIBLE);
        btnAction.setVisibility(View.VISIBLE);

        btnAction.setEnabled(true);
        recordButton.setEnabled(true);

        themeStyler.applyReportingTheme(mode);
    }

    // MODIFIED: Delegate submission to a separate method
    private void setupActionButton() {

        btnAction.setOnClickListener(v -> {

            if (currentState == AppState.REPORTING) {
                submitEmergencyReport();
            }
        });
    }

    // NEW: Actual emergency report submission
    private void submitEmergencyReport() {

        if (currentState != AppState.REPORTING) {
            return;
        }

        if (activeMode == null || currentReportId == null) {

            Toast.makeText(
                    this,
                    "Invalid emergency report.",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        // Change state before finishing the recording
        // to prevent recursive submission callbacks
        currentState = AppState.SUBMITTING;

        btnAction.setEnabled(false);

        // Finish recording if still ongoing
        if (voiceController.isRecording()) {
            voiceController.finishRecording();
        }

        // Ensure a valid recording exists
        if (!voiceController.hasRecordedAudio()) {

            currentState = AppState.REPORTING;
            btnAction.setEnabled(true);
            recordButton.setEnabled(true);

            Toast.makeText(
                    this,
                    "Please record a valid voice message.",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        // Prevent another recording during submission
        recordButton.setEnabled(false);

        // Display compact loading spinner
        submissionDialog.showSpinnerOnly();

        // Submit emergency report to Firestore
        reportRepository.submitReport(
                currentReportId,
                activeMode,
                new ReportRepository.ReportCallback() {

                    @Override
                    public void onSuccess(String reportId) {

                        if (isFinishing() || isDestroyed()) {
                            return;
                        }

                        handleSubmissionSuccess();
                    }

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

    // NEW: Handle successful Firestore submission
    private void handleSubmissionSuccess() {

        submissionDialog.dismiss();

        currentState = AppState.CONFIRMATION;

        themeStyler.applyIdleTheme();

        layoutReportingForm.setVisibility(View.GONE);
        btnAction.setVisibility(View.GONE);
        layoutDraggableSOS.setVisibility(View.VISIBLE);

        // Temporary test confirmation
        Toast.makeText(
                this,
                "Test report saved successfully.",
                Toast.LENGTH_LONG
        ).show();

        // Restore the idle state after testing
        resetToIdle();

        // Enable the following instead of resetToIdle()
        // once actual emergency reporting is ready:
        // confirmationDialog.show();
    }

    // NEW: Handle unsuccessful submission
    private void handleSubmissionFailure(String message) {

        submissionDialog.dismiss();

        // Retain the report ID and recorded audio
        currentState = AppState.REPORTING;

        btnAction.setEnabled(true);
        recordButton.setEnabled(true);

        Toast.makeText(
                this,
                message,
                Toast.LENGTH_LONG
        ).show();
    }

    private void setupBackNavigation() {

        getOnBackPressedDispatcher().addCallback(
                this,
                new OnBackPressedCallback(true) {

                    @Override
                    public void handleOnBackPressed() {

                        // NEW: Prevent accidental navigation
                        // while submission is in progress
                        if (currentState == AppState.SUBMITTING) {
                            return;
                        }

                        if (currentState != AppState.IDLE) {

                            resetToIdle();

                        } else {

                            setEnabled(false);

                            getOnBackPressedDispatcher()
                                    .onBackPressed();
                        }
                    }
                }
        );
    }

    private void resetToIdle() {

        currentState = AppState.IDLE;
        activeMode = null;

        // NEW: Clear the previous report ID
        currentReportId = null;

        voiceController.reset();
        themeStyler.applyIdleTheme();

        btnAction.setEnabled(true);
        recordButton.setEnabled(true);

        btnAction.setVisibility(View.GONE);
        layoutReportingForm.setVisibility(View.GONE);
        layoutDraggableSOS.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onDestroy() {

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