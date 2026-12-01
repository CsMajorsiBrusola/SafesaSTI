package com.safesasti.app.ui;

import android.annotation.SuppressLint;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.safesasti.app.model.SOSMode;

/**
 * Manages radial drag gestures used to select and activate
 * emergency reporting categories.
 *
 * Handles draggable view movement, distance restrictions,
 * angular category detection, haptic feedback, and position resetting.
 *
 * Supports long-press detection for activating the Rescue Beacon
 * without interfering with existing emergency reporting gestures.
 *
 * Communicates gesture events to the calling activity through
 * the DragListener interface.
 */
public class RadialDragController {

    /**
     * Callback interface for handling radial drag interactions
     * and Rescue Beacon activation.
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

        /**
         * Called when the user continuously holds the draggable
         * view for the required Rescue Beacon activation duration.
         */
        void onRescueBeaconTriggered();

        /** Called when the Rescue Beacon hold gesture begins. */
        default void onBeaconHoldStarted() {}

        /** Called when the hold ends through cancellation or completion. */
        default void onBeaconHoldEnded() {}
    }

    // Required hold duration for Rescue Beacon activation.
    private static final long BEACON_HOLD_DURATION_MS = 3000L;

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

    // Maximum finger movement permitted during a long press.
    private final float touchSlop;

    // Handler responsible for scheduling Rescue Beacon activation.
    private final Handler holdHandler =
            new Handler(Looper.getMainLooper());

    // Runnable responsible for triggering the Rescue Beacon.
    private final Runnable beaconRunnable =
            this::triggerRescueBeacon;

    // Indicates whether a touch gesture is currently active.
    private boolean isTouchActive = false;

    // Tracks whether hold feedback is active to avoid duplicate end callbacks.
    private boolean isBeaconHoldPending = false;

    // Indicates whether intentional dragging has been detected.
    private boolean isDragging = false;

    // Prevents a beacon gesture from also triggering an SOS report.
    private boolean isBeaconTriggered = false;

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
     * Retrieves Android's scaled touch slop to distinguish
     * intentional dragging from minor finger movements.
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

        this.touchSlop = ViewConfiguration
                .get(draggableView.getContext())
                .getScaledTouchSlop();
    }

    /**
     * Registers the touch listener responsible for handling
     * radial drag and long-press gestures.
     *
     * Processes initial touch events, movement, emergency category
     * previews, gesture completion, and gesture cancellation.
     *
     * An emergency category is activated only when the user
     * releases the draggable view at or beyond the activation threshold.
     *
     * The Rescue Beacon is activated when the user continuously
     * holds the view without intentionally dragging it.
     */
    @SuppressLint("ClickableViewAccessibility")
    public void attach() {

        draggableView.setOnTouchListener((v, event) -> {

            switch (event.getActionMasked()) {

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

                    // Initialize the gesture state.
                    isTouchActive = true;
                    isDragging = false;
                    isBeaconTriggered = false;

                    // Begin monitoring for Rescue Beacon activation.
                    startBeaconHoldTimer();

                    return true;

                case MotionEvent.ACTION_MOVE:

                    // Ignore movement after Rescue Beacon activation
                    // or cancellation of the current touch gesture.
                    if (!isTouchActive || isBeaconTriggered) {
                        return true;
                    }

                    // Calculate horizontal and vertical displacement
                    // relative to the original view position.
                    float dx = (event.getRawX() + dX) - initialX;
                    float dy = (event.getRawY() + dY) - initialY;

                    // Calculate the radial distance using the
                    // Pythagorean theorem.
                    float distance = (float) Math.hypot(dx, dy);

                    // Cancel Rescue Beacon activation when intentional
                    // dragging exceeds Android's touch slop threshold.
                    if (!isDragging) {

                        if (distance <= touchSlop) {
                            return true;
                        }

                        isDragging = true;
                        cancelBeaconHoldTimer();
                    }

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

                case MotionEvent.ACTION_POINTER_DOWN:

                    // Cancel the gesture when an additional finger
                    // touches the screen to prevent accidental activation.
                    cancelCurrentGesture();

                    return true;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:

                    // Stop any pending Rescue Beacon activation.
                    cancelBeaconHoldTimer();

                    // Ignore release events from canceled gestures.
                    if (!isTouchActive) {
                        return true;
                    }

                    isTouchActive = false;

                    // Prevent Rescue Beacon activation from also
                    // triggering an emergency reporting category.
                    if (isBeaconTriggered) {

                        resetPositionImmediate();

                        isBeaconTriggered = false;
                        isDragging = false;
                        lastHoveredMode = null;

                        return true;
                    }

                    // Calculate the final displacement of the draggable view.
                    float finalDx = v.getX() - initialX;
                    float finalDy = v.getY() - initialY;

                    float finalDistance =
                            (float) Math.hypot(finalDx, finalDy);

                    // Activate an emergency category only when the
                    // user intentionally releases the view beyond
                    // the required activation threshold.
                    if (event.getActionMasked() == MotionEvent.ACTION_UP
                            && isDragging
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

                    // Clear the previous category and gesture state
                    // in preparation for the next interaction.
                    lastHoveredMode = null;
                    isDragging = false;

                    return true;
            }

            // Consume remaining events belonging to the touch gesture.
            return true;
        });
    }

    /**
     * Starts the Rescue Beacon hold timer.
     *
     * Removes any previously scheduled activation before scheduling
     * a new callback to prevent duplicate beacon activation.
     * Notifies the activity to begin inward wave feedback.
     */
    private void startBeaconHoldTimer() {

        cancelBeaconHoldTimer();

        isBeaconHoldPending = true;
        listener.onBeaconHoldStarted();

        holdHandler.postDelayed(
                beaconRunnable,
                BEACON_HOLD_DURATION_MS
        );
    }

    /**
     * Cancels any pending Rescue Beacon activation.
     *
     * Called when the user releases the draggable view,
     * begins dragging, completes the hold, or cancels the current gesture.
     * Notifies the activity once to end inward wave feedback.
     */
    private void cancelBeaconHoldTimer() {

        holdHandler.removeCallbacks(beaconRunnable);

        // End visual feedback exactly once for each pending hold.
        if (isBeaconHoldPending) {
            isBeaconHoldPending = false;
            listener.onBeaconHoldEnded();
        }
    }

    /**
     * Activates the Rescue Beacon after the required hold duration.
     *
     * Verifies that the touch gesture remains active and that
     * intentional dragging has not occurred.
     *
     * Provides haptic feedback, restores the draggable view,
     * and notifies the calling activity of successful activation.
     */
    private void triggerRescueBeacon() {

        if (!isTouchActive
                || isDragging
                || isBeaconTriggered
                || !draggableView.isShown()
                || !draggableView.isAttachedToWindow()) {

            cancelBeaconHoldTimer();
            return;
        }

        // Prevent additional activation during the same gesture.
        isBeaconTriggered = true;

        // End inward feedback before notifying the activity to toggle playback.
        cancelBeaconHoldTimer();

        // Restore the draggable view to its original position.
        resetPositionImmediate();

        lastHoveredMode = null;

        // Restore the neutral emergency reporting interface.
        listener.onNeutralZone();

        // Provide haptic confirmation of beacon activation.
        draggableView.performHapticFeedback(
                HapticFeedbackConstants.LONG_PRESS
        );

        // Notify the activity to activate the Rescue Beacon.
        listener.onRescueBeaconTriggered();
    }

    /**
     * Cancels the current touch gesture and any pending
     * Rescue Beacon activation.
     *
     * Restores the draggable view and clears gesture state
     * to prevent unintended emergency activation.
     *
     * May also be called by the activity when it enters
     * an inactive lifecycle state.
     */
    public void cancelCurrentGesture() {

        cancelBeaconHoldTimer();

        if (!isTouchActive) {
            return;
        }

        isTouchActive = false;
        isDragging = false;
        isBeaconTriggered = false;

        lastHoveredMode = null;

        draggableView.animate().cancel();

        resetPositionImmediate();

        listener.onNeutralZone();
    }

    /**
     * Immediately restores the draggable view to its original
     * position captured at the beginning of the drag gesture.
     *
     * Used when an emergency category or Rescue Beacon has been
     * successfully selected and an animated reset is unnecessary.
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