package com.example.myapplication.ui;

import android.annotation.SuppressLint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import com.example.myapplication.model.SOSMode;

public class RadialDragController {

    public interface DragListener {
        void onNeutralZone();
        void onModeHovered(SOSMode mode);
        void onModeTriggered(SOSMode mode);
    }

    private final View draggableView;
    private final DragListener listener;
    private final float dragThreshold;
    private final float previewThreshold;
    private final float maxDragRadius;

    private float dX, dY;
    private float initialX, initialY;
    private SOSMode lastHoveredMode = null;

    public RadialDragController(View draggableView, float dragThreshold, DragListener listener) {
        this.draggableView = draggableView;
        this.dragThreshold = dragThreshold;
        this.previewThreshold = 40f;
        this.maxDragRadius = dragThreshold * 1.5f;
        this.listener = listener;
    }

    @SuppressLint("ClickableViewAccessibility")
    public void attach() {
        draggableView.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().cancel();
                    dX = v.getX() - event.getRawX();
                    dY = v.getY() - event.getRawY();
                    initialX = v.getX();
                    initialY = v.getY();
                    lastHoveredMode = null;
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float dx = (event.getRawX() + dX) - initialX;
                    float dy = (event.getRawY() + dY) - initialY;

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
                        lastHoveredMode = null;
                        listener.onNeutralZone();
                    } else {
                        SOSMode currentMode = getModeFromAngle(dx, dy);
                        if (currentMode != lastHoveredMode) {
                            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                            lastHoveredMode = currentMode;
                        }
                        listener.onModeHovered(currentMode);
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    float finalDx = v.getX() - initialX;
                    float finalDy = v.getY() - initialY;
                    float finalDistance = (float) Math.hypot(finalDx, finalDy);

                    if (event.getAction() == MotionEvent.ACTION_UP && finalDistance >= dragThreshold) {
                        resetPositionImmediate();
                        listener.onModeTriggered(getModeFromAngle(finalDx, finalDy));
                    } else {
                        v.animate().x(initialX).y(initialY).setDuration(150).start();
                        listener.onNeutralZone();
                    }
                    lastHoveredMode = null;
                    return true;
            }
            return false;
        });
    }

    public void resetPositionImmediate() {
        draggableView.setX(initialX);
        draggableView.setY(initialY);
    }

    private SOSMode getModeFromAngle(float dx, float dy) {
        double angle = Math.toDegrees(Math.atan2(dy, dx));
        if (angle >= -150 && angle < -30) {
            return SOSMode.FIRERESCUE;
        } else if (angle >= -30 && angle < 90) {
            return SOSMode.SECURITY;
        } else {
            return SOSMode.MEDICAL;
        }
    }
}