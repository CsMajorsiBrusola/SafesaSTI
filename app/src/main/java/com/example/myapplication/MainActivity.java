package com.example.myapplication;

import android.graphics.Color;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;

public class MainActivity extends AppCompatActivity {

    private enum SOSMode { MEDICAL, SECURITY, FIRERESCUE }
    private enum AppState { IDLE, MEDICAL_FORM, SECURITY_FORM, FIRERESCUE_FORM, CONFIRMATION }

    private RelativeLayout rootLayout;
    private RelativeLayout layoutDraggableSOS;
    private LinearLayout layoutReportingForm;
    private CardView cardConfirmation;
    private TextView tvHeaderTitle;
    private TextView tvSwipeHint;
    private TextView btnSos;
    private ImageButton btnRecord;
    private TextView tvRecordStatus;
    private Button btnAction;

    private SOSMode activeMode = null;
    private AppState currentState = AppState.IDLE;

    private float dX, dY;
    private float initialX, initialY;
    private boolean isRecording = false;
    private boolean hasRecorded = false;

    private static final float DRAG_THRESHOLD = 250f;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Bind Views
        rootLayout = findViewById(R.id.rootLayout);
        layoutDraggableSOS = findViewById(R.id.layoutDraggableSOS);
        layoutReportingForm = findViewById(R.id.layoutReportingForm);
        cardConfirmation = findViewById(R.id.cardConfirmation);
        tvSwipeHint = findViewById(R.id.tvSwipeHint);
        btnSos = findViewById(R.id.btnSos);
        btnRecord = findViewById(R.id.btnRecord);
        tvRecordStatus = findViewById(R.id.tvRecordStatus);
        btnAction = findViewById(R.id.btnAction);

        setupDraggableButton();
        setupReportingListeners();
    }

    private void setupDraggableButton() {
        final float previewThreshold = 50f;
        final float maxDragRadius = DRAG_THRESHOLD * 1.2f;

        btnSos.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    dX = v.getX() - event.getRawX();
                    dY = v.getY() - event.getRawY();
                    initialX = v.getX();
                    initialY = v.getY();
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float dx = (event.getRawX() + dX) - initialX;
                    float dy = (event.getRawY() + dY) - initialY;

                    // Prevent dragging into the bottom dead-zone
                    if (dy > 0) {
                        dy = 0;
                    }

                    // Clamp distance to a smooth circular boundary
                    float distance = (float) Math.hypot(dx, dy);
                    if (distance > maxDragRadius) {
                        float scale = maxDragRadius / distance;
                        dx *= scale;
                        dy *= scale;
                        distance = maxDragRadius;
                    }

                    v.setX(initialX + dx);
                    v.setY(initialY + dy);

                    if (distance < previewThreshold) {
                        rootLayout.setBackgroundColor(Color.parseColor("#1E1E1E"));
                        tvSwipeHint.setText("◄ Medical  |  ▲ Fire & Rescue |  Security ►");
                    } else {
                        SOSMode hoveredMode = getModeFromAngle(dx, dy);
                        updatePreviewUI(hoveredMode);
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    float finalDx = v.getX() - initialX;
                    float finalDy = v.getY() - initialY;
                    float finalDistance = (float) Math.hypot(finalDx, finalDy);

                    if (event.getAction() == MotionEvent.ACTION_UP && finalDistance >= DRAG_THRESHOLD) {
                        enterReportingState(getModeFromAngle(finalDx, finalDy));
                    } else {
                        v.animate().x(initialX).y(initialY).setDuration(150).start();
                        rootLayout.setBackgroundColor(Color.parseColor("#1E1E1E"));
                        tvSwipeHint.setText("◄ Medical  |  ▲ Fire  |  Security ►");
                    }
                    return true;
            }
            return false;
        });
    }

    private SOSMode getModeFromAngle(float dx, float dy) {
        // atan2 returns degrees from -180 to 180 (0 = Right, -90 = Straight Up, -180/180 = Left)
        double angle = Math.toDegrees(Math.atan2(dy, dx));

        if (angle >= -135 && angle <= -45) {
            return SOSMode.FIRERESCUE;      // Top 90-degree wedge
        } else if (angle < -135 || angle > 135) {
            return SOSMode.MEDICAL;   // Left wedge
        } else {
            return SOSMode.SECURITY;  // Right wedge
        }
    }

    private void updatePreviewUI(SOSMode mode) {
        if (mode == SOSMode.FIRERESCUE) {
            rootLayout.setBackgroundColor(Color.parseColor("#152B18"));
            tvSwipeHint.setText("▲ Release for Fire SOS");
        } else if (mode == SOSMode.MEDICAL) {
            rootLayout.setBackgroundColor(Color.parseColor("#2B2815"));
            tvSwipeHint.setText("◄ Release for Medical SOS");
        } else {
            rootLayout.setBackgroundColor(Color.parseColor("#15232B"));
            tvSwipeHint.setText("Release for Security SOS ►");
        }
    }

    private void enterReportingState(SOSMode mode) {
        activeMode = mode;
        btnSos.setX(initialX);

        layoutDraggableSOS.setVisibility(View.GONE);
        layoutReportingForm.setVisibility(View.VISIBLE);
        cardConfirmation.setVisibility(View.GONE);

        if (mode == SOSMode.MEDICAL) {
            currentState = AppState.MEDICAL_FORM;
            rootLayout.setBackgroundColor(Color.parseColor("#FFFFEB3B"));
            tvHeaderTitle.setText("Medical SOS");
            btnAction.setBackgroundColor(Color.parseColor("#0055FF"));
            btnAction.setTextColor(Color.WHITE);
        } else {
            currentState = AppState.SECURITY_FORM;
            rootLayout.setBackgroundColor(Color.parseColor("#0088CC"));
            tvHeaderTitle.setText("SECURITY SOS");
            btnAction.setBackgroundColor(Color.parseColor("#FFFFEB3B"));
            btnAction.setTextColor(Color.BLACK);
        }

        btnAction.setText("Send");
    }

    private void setupReportingListeners() {
        btnRecord.setOnClickListener(v -> {
            if (isRecording) {
                isRecording = false;
                hasRecorded = true;
                btnRecord.setBackgroundResource(R.drawable.bg_circle_gray);
                tvRecordStatus.setText("Voice Message Recorded ✓");
            } else {
                isRecording = true;
                btnRecord.setBackgroundResource(R.drawable.bg_circle_red);
                tvRecordStatus.setText("Recording Voice Message...");
            }
        });

        btnAction.setOnClickListener(v -> {
            if (currentState == AppState.MEDICAL_FORM || currentState == AppState.SECURITY_FORM) {
                currentState = AppState.CONFIRMATION;
                layoutReportingForm.setVisibility(View.GONE);
                cardConfirmation.setVisibility(View.VISIBLE);
                btnAction.setText("Close");
            } else if (currentState == AppState.CONFIRMATION) {
                resetToIdle();
            }
        });
    }

    private void resetToIdle() {
        currentState = AppState.IDLE;
        activeMode = null;
        isRecording = false;
        hasRecorded = false;

        rootLayout.setBackgroundColor(Color.parseColor("#1E1E1E"));
        tvHeaderTitle.setText("SWIPE RED BUTTON\n◄ MEDICAL  |  SECURITY ►");
        tvRecordStatus.setText("Tap icon to record voice message");
        btnRecord.setBackgroundResource(R.drawable.bg_circle_gray);

        layoutReportingForm.setVisibility(View.GONE);
        cardConfirmation.setVisibility(View.GONE);
        layoutDraggableSOS.setVisibility(View.VISIBLE);
    }
}