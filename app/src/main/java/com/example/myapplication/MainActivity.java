package com.example.myapplication;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;

import com.example.myapplication.audio.VoiceRecorderController;
import com.example.myapplication.model.AppState;
import com.example.myapplication.model.SOSMode;
import com.example.myapplication.ui.RadialDragController;
import com.example.myapplication.ui.SOSThemeStyler;
import com.example.myapplication.data.UserSessionManager;
import com.example.myapplication.ui.AutoDismissNoticeController;

public class MainActivity extends AppCompatActivity {

    private UserSessionManager sessionManager;
    private TextView tvReporterInfo;
    private static final float DRAG_THRESHOLD = 150f;

    private RelativeLayout layoutDraggableSOS;
    private LinearLayout layoutReportingForm;
    private CardView cardConfirmation;
    private Button btnAction;

    private SOSThemeStyler themeStyler;
    private VoiceRecorderController voiceController;

    private SOSMode activeMode = null;
    private AppState currentState = AppState.IDLE;
    private AutoDismissNoticeController dispatchNoticeController;


    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN
                && cardConfirmation != null
                && dispatchNoticeController != null
                && cardConfirmation.getVisibility() == View.VISIBLE) {

            Rect cardBounds = new Rect();
            cardConfirmation.getGlobalVisibleRect(cardBounds);

            if (!cardBounds.contains(
                    (int) event.getRawX(),
                    (int) event.getRawY())) {

                dispatchNoticeController.dismiss();
                return true;
            }
        }

        return super.dispatchTouchEvent(event);
    }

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
        // Screen views used when switching between idle, reporting, and confirmation.
        layoutDraggableSOS = findViewById(R.id.layoutDraggableSOS);
        layoutReportingForm = findViewById(R.id.layoutReportingForm);
        cardConfirmation = findViewById(R.id.cardConfirmation);
        btnAction = findViewById(R.id.btnAction);

        // Reporter details are filled in from the current session when the form opens.
        tvReporterInfo = findViewById(R.id.tvReporterInfo);
        sessionManager = new UserSessionManager(this);

        // Closing the confirmation card or reaching its 11-second timeout returns to idle.
        dispatchNoticeController = new AutoDismissNoticeController(
                cardConfirmation, 5000, this::resetToIdle);
        dispatchNoticeController.attach();

        // The theme styler updates the screen during swipe previews and reporting.
        RelativeLayout rootLayout = findViewById(R.id.rootLayout);
        TextView HeaderHint = findViewById(R.id.tvHeaderTitle);
        themeStyler = new SOSThemeStyler(rootLayout, HeaderHint, btnAction);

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

        // Register the gesture and recording listeners after both controllers are set up.
        dragController.attach();
        voiceController.attach();
    }

    @SuppressLint("SetTextI18n")
    private void enterReportingState(SOSMode mode) {
        activeMode = mode;
        currentState = AppState.REPORTING;

        String userId = sessionManager.getUserId();
        String userRole = sessionManager.getUserRole();
        tvReporterInfo.setText(userRole + " ID: " + userId);

        layoutDraggableSOS.setVisibility(View.GONE);
        layoutReportingForm.setVisibility(View.VISIBLE);
        cardConfirmation.setVisibility(View.GONE);
        btnAction.setVisibility(View.VISIBLE);

        themeStyler.applyReportingTheme(mode);
    }

    @SuppressLint("SetTextI18n")
    private void setupActionButton() {
        btnAction.setOnClickListener(v -> {
            if (currentState == AppState.REPORTING) {
                currentState = AppState.CONFIRMATION;
                layoutReportingForm.setVisibility(View.GONE);
                btnAction.setVisibility(View.GONE);
                cardConfirmation.setVisibility(View.VISIBLE);

                // Auto-close the entire confirmation card after 4 seconds, or close immediately when tapped
                dispatchNoticeController.show();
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

        if (dispatchNoticeController != null) {
            dispatchNoticeController.cancel();
        }

        voiceController.reset();
        themeStyler.applyIdleTheme();

        layoutReportingForm.setVisibility(View.GONE);
        cardConfirmation.setVisibility(View.GONE);
        layoutDraggableSOS.setVisibility(View.VISIBLE);
    }
}