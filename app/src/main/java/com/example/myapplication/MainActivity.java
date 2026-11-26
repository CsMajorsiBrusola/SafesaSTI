package com.example.myapplication;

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

import com.example.myapplication.audio.VoiceRecorderController;
import com.example.myapplication.model.AppState;
import com.example.myapplication.model.SOSMode;
import com.example.myapplication.ui.RadialDragController;
import com.example.myapplication.ui.SOSConfirmationDialogController;
import com.example.myapplication.ui.SOSThemeStyler;

public class MainActivity extends AppCompatActivity {

    private static final float DRAG_THRESHOLD = 150f;
    private static final long CONFIRMATION_TIMEOUT_MS = 5000L;

    private RelativeLayout layoutDraggableSOS;
    private LinearLayout layoutReportingForm;
    private Button btnAction;

    private SOSThemeStyler themeStyler;
    private VoiceRecorderController voiceController;
    private SOSConfirmationDialogController confirmationDialog;

    private SOSMode activeMode = null;
    private AppState currentState = AppState.IDLE;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        bindAndInitializeControllers();
        setupActionButton();
        setupBackNavigation();
        resetToIdle();
    }

    private void bindAndInitializeControllers() {
        layoutDraggableSOS = findViewById(R.id.layoutDraggableSOS);
        layoutReportingForm = findViewById(R.id.layoutReportingForm);
        btnAction = findViewById(R.id.btnAction);

        // Genuine popup dialog that dims the screen and resets to idle when dismissed or timed out.
        confirmationDialog = new SOSConfirmationDialogController(
                this, CONFIRMATION_TIMEOUT_MS, this::resetToIdle);

        // The theme styler updates the screen and top header during swipe previews and reporting.
        RelativeLayout rootLayout = findViewById(R.id.rootLayout);
        TextView headerHint = findViewById(R.id.tvHeaderTitle);
        themeStyler = new SOSThemeStyler(rootLayout, headerHint, btnAction);

        // When recording completes, use the same submit button as manual submission.
        ImageButton recordButton = findViewById(R.id.btnRecord);
        TextView recordStatus = findViewById(R.id.tvRecordStatus);
        voiceController = new VoiceRecorderController(
                recordButton, recordStatus, 15_000, () -> {
            if (currentState == AppState.REPORTING) {
                btnAction.performClick();
            }
        });

        // Dragging previews a mode. Triggering a mode opens the reporting form.
        TextView sosButton = findViewById(R.id.btnSos);
        RadialDragController dragController = new RadialDragController(
                sosButton, DRAG_THRESHOLD, new RadialDragController.DragListener() {
            @Override
            public void onNeutralZone() {
                themeStyler.applyPreviewNeutral();
            }

            @Override
            public void onModeHovered(SOSMode mode) {
                themeStyler.applyPreviewTheme(mode);
            }

            @Override
            public void onModeTriggered(SOSMode mode) {
                enterReportingState(mode);
            }
        });

        dragController.attach();
        voiceController.attach();
    }

    @SuppressLint("SetTextI18n")
    private void enterReportingState(SOSMode mode) {
        activeMode = mode;
        currentState = AppState.REPORTING;

        layoutDraggableSOS.setVisibility(View.GONE);
        layoutReportingForm.setVisibility(View.VISIBLE);
        btnAction.setVisibility(View.VISIBLE);

        themeStyler.applyReportingTheme(mode);
    }

    private void setupActionButton() {
        btnAction.setOnClickListener(v -> {
            if (currentState == AppState.REPORTING) {

                // ADDED: Change state first to prevent recursive
                // submission through onRecordingFinished()
                currentState = AppState.CONFIRMATION;

                // ADDED: Finish the recording if it is still ongoing
                if (voiceController.isRecording()) {
                    voiceController.finishRecording();
                }

                // ADDED: Check if the audio was successfully saved
                if (!voiceController.hasRecordedAudio()) {

                    // Return to reporting state if recording failed
                    currentState = AppState.REPORTING;

                    Toast.makeText(this,
                            "Please record a valid voice message.",
                            Toast.LENGTH_SHORT).show();

                    return;
                }

                // Existing code: Restore the idle SOS background
                themeStyler.applyIdleTheme();
                layoutReportingForm.setVisibility(View.GONE);
                btnAction.setVisibility(View.GONE);
                layoutDraggableSOS.setVisibility(View.VISIBLE);

                confirmationDialog.show();
            }
        });
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (currentState != AppState.IDLE) {
                    resetToIdle();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    private void resetToIdle() {
        currentState = AppState.IDLE;
        activeMode = null;

        voiceController.reset();
        themeStyler.applyIdleTheme();

        layoutReportingForm.setVisibility(View.GONE);
        layoutDraggableSOS.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onDestroy() {

        // ADDED: Release recording resources
        if (voiceController != null) {
            voiceController.reset();
        }

        if (confirmationDialog != null) {
            confirmationDialog.dismiss();
        }

        super.onDestroy();
    }
}