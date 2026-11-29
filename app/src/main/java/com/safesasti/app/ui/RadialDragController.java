package com.safesasti.app.ui;

import android.annotation.SuppressLint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import com.safesasti.app.model.SOSMode;

/**
 * Manages radial drag gestures used to select and activate
 * emergency reporting categories.
 *
 * Handles draggable view movement, distance restrictions,
 * angular category detection, haptic feedback, and position resetting.
 *
 * Communicates gesture events to the calling activity through
 * the DragListener interface.
 */
public class RadialDragController {

    /**
     * Callback interface for handling radial drag interactions.
     */
    public interface DragListener {

        /**
         * Called when the draggable view enters the neutral zone
         * or when a drag gesture is canceled.
         */
        void onNeutralZone();

        /**
         * Called while the draggable view previews an emergency category.
         *
         * @param mode Emergency category currently being previewed.
         */
        void onModeHovered(SOSMode mode);

        /**
         * Called when the user releases the draggable view
         * beyond the required activation threshold.
         *
         * @param mode Selected emergency category.
         */
        void onModeTriggered(SOSMode mode);
    }

    // View that responds to radial drag gestures.
    private final View draggableView;

    // Listener receiving radial drag interaction events.
    private final DragListener listener;

    // Minimum drag distance required to activate an emergency category.
    private final float dragThreshold;

    // Minimum drag distance required to preview an emergency category.
    private final float previewThreshold;

    // Maximum permitted displacement from the initial position.
    private final float maxDragRadius;

    // Touch offsets used to preserve the initial touch position.
    private float dX, dY;

    // Original view coordinates captured when a drag begins.
    private float initialX, initialY;

    // Previously previewed category used to control haptic feedback.
    private SOSMode lastHoveredMode = null;

    /**
     * Initializes the radial drag controller with its required
     * movement thresholds and interaction listener.
     *
     * Sets the preview threshold to 40 pixels and limits the
     * maximum drag radius to twice the activation threshold.
     *
     * @param draggableView View that responds to drag gestures.
     * @param dragThreshold Minimum activation distance in pixels.
     * @param listener Callback receiving drag interaction events.
     */
    public RadialDragController(
            View draggableView,
            float dragThreshold,
            DragListener listener
    ) {

        this.draggableView = draggableView;
        this.dragThreshold = dragThreshold;
        this.previewThreshold = 40f;
        this.maxDragRadius = dragThreshold * 2.0f;
        this.listener = listener;
    }

    /**
     * Registers the touch listener responsible for handling
     * radial drag gestures.
     *
     * Processes initial touch events, movement, emergency category
     * previews, gesture completion, and gesture cancellation.
     *
     * An emergency category is activated only when the user
     * releases the draggable view at or beyond the activation threshold.
     */
    @SuppressLint("ClickableViewAccessibility")
    public void attach() {

        draggableView.setOnTouchListener((v, event) -> {

            switch (event.getAction()) {

                case MotionEvent.ACTION_DOWN:

                    // Stop any existing position reset animation.
                    v.animate().cancel();

                    // Calculate touch offsets to prevent the view
                    // from jumping directly to the touch coordinates.
                    dX = v.getX() - event.getRawX();
                    dY = v.getY() - event.getRawY();

                    // Store the original position of the draggable view.
                    initialX = v.getX();
                    initialY = v.getY();

                    lastHoveredMode = null;

                    return true;

                case MotionEvent.ACTION_MOVE:

                    // Calculate horizontal and vertical displacement
                    // relative to the original view position.
                    float dx = (event.getRawX() + dX) - initialX;
                    float dy = (event.getRawY() + dY) - initialY;

                    // Calculate the radial distance using the
                    // Pythagorean theorem.
                    float distance = (float) Math.hypot(dx, dy);

                    // Restrict movement to the maximum drag radius
                    // while preserving the original drag direction.
                    if (distance > maxDragRadius) {

                        float scale = maxDragRadius / distance;

                        dx *= scale;
                        dy *= scale;

                        distance = maxDragRadius;
                    }

                    // Update the draggable view's position.
                    v.setX(initialX + dx);
                    v.setY(initialY + dy);

                    // Restore the neutral interface when the view
                    // remains within the preview threshold.
                    if (distance < previewThreshold) {

                        lastHoveredMode = null;
                        listener.onNeutralZone();

                    } else {

                        // Determine the emergency category based
                        // on the current drag direction.
                        SOSMode currentMode = getModeFromAngle(dx, dy);

                        // Provide haptic feedback only when entering
                        // a different emergency selection zone.
                        if (currentMode != lastHoveredMode) {

                            v.performHapticFeedback(
                                    HapticFeedbackConstants.CLOCK_TICK
                            );

                            lastHoveredMode = currentMode;
                        }

                        // Notify the activity to update the preview interface.
                        listener.onModeHovered(currentMode);
                    }

                    return true;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:

                    // Calculate the final displacement of the draggable view.
                    float finalDx = v.getX() - initialX;
                    float finalDy = v.getY() - initialY;

                    float finalDistance =
                            (float) Math.hypot(finalDx, finalDy);

                    // Activate an emergency category only when the
                    // user intentionally releases the view beyond
                    // the required activation threshold.
                    if (event.getAction() == MotionEvent.ACTION_UP
                            && finalDistance >= dragThreshold) {

                        // Restore the view before entering reporting mode.
                        resetPositionImmediate();

                        listener.onModeTriggered(
                                getModeFromAngle(finalDx, finalDy)
                        );

                    } else {

                        // Animate the view back to its original position
                        // when the gesture is canceled or insufficient.
                        v.animate()
                                .x(initialX)
                                .y(initialY)
                                .setDuration(150)
                                .start();

                        listener.onNeutralZone();
                    }

                    // Clear the previous category for the next gesture.
                    lastHoveredMode = null;

                    return true;
            }

            // Allow unhandled touch events to follow normal processing.
            return false;
        });
    }

    /**
     * Immediately restores the draggable view to its original
     * position captured at the beginning of the drag gesture.
     *
     * Used when an emergency category has been successfully selected
     * and an animated position reset is unnecessary.
     */
    public void resetPositionImmediate() {

        draggableView.setX(initialX);
        draggableView.setY(initialY);
    }

    /**
     * Determines the emergency category associated with
     * a given drag direction.
     *
     * Converts horizontal and vertical displacement into an angle
     * using atan2(), then divides the radial interface into
     * three 120-degree emergency selection zones.
     *
     * Accounts for Android's coordinate system, where positive
     * vertical displacement points downward.
     *
     * @param dx Horizontal displacement from the original position.
     * @param dy Vertical displacement from the original position.
     * @return Emergency category corresponding to the drag direction.
     */
    private SOSMode getModeFromAngle(float dx, float dy) {

        // Convert the drag direction from radians to degrees.
        double angle = Math.toDegrees(Math.atan2(dy, dx));

        // Upper selection zone: Fire and Rescue.
        if (angle >= -150 && angle < -30) {

            return SOSMode.FIRERESCUE;

            // Lower-right selection zone: Security.
        } else if (angle >= -30 && angle < 90) {

            return SOSMode.SECURITY;

            // Lower-left selection zone: Medical.
        } else {

            return SOSMode.MEDICAL;
        }
    }
}
