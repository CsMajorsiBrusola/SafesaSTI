package com.safesasti.app.ui;

import android.annotation.SuppressLint;
import android.os.Handler;
import android.os.Looper;
import android.text.Layout;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.TextView;

import com.safesasti.app.model.SOSMode;

import java.util.EnumMap;

/**
 * Manages radial drag gestures used to select and activate
 * emergency reporting categories.
 *
 * <p>Handles draggable view movement, distance restrictions,
 * angular category detection, haptic feedback, and position resetting.
 *
 * <p>Supports long-press detection for activating the Rescue Beacon
 * without interfering with existing emergency reporting gestures.
 *
 * <p>Integrates with the Reporter Conduct Management System (RCMS)
 * by allowing emergency reporting gestures to be disabled independently
 * of Rescue Beacon activation.
 *
 * <p>Communicates gesture events to the calling activity through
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
         * within a category label's activation region.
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

    private final EnumMap<SOSMode, TextView> categoryLabels = new EnumMap<>(SOSMode.class);
    private final float activationTolerance;

    // Computed from the current label positions when a gesture starts.
    private float maxDragRadius;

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

    // Controls emergency reporting gestures independently
    // of Rescue Beacon long-press functionality.
    private boolean reportingEnabled = true;

    // Touch offsets used to preserve the initial touch position.
    private float dX, dY;

    // Original view coordinates captured when a drag begins.
    private float initialX, initialY;

    // Indicates whether the original view position has been captured.
    private boolean positionInitialized = false;

    // Previously previewed category used to control haptic feedback.
    private SOSMode lastHoveredMode = null;

    /**
     * Initializes the radial drag controller with the category labels.
     * The labels and draggable view share the same parent.
     *
     * <p>Retrieves Android's scaled touch slop to distinguish
     * intentional dragging from minor finger movements.
     *
     * @param draggableView View that responds to drag gestures.
     * @param medicalLabel Rendered label for the left drag region.
     * @param fireLabel Rendered label for the upward drag region.
     * @param securityLabel Rendered label for the right drag region.
     * @param listener Callback receiving drag interaction events.
     */
    public RadialDragController(
            View draggableView,
            TextView medicalLabel,
            TextView fireLabel,
            TextView securityLabel,
            DragListener listener
    ) {

        this.draggableView = draggableView;
        this.listener = listener;
        categoryLabels.put(SOSMode.MEDICAL, medicalLabel);
        categoryLabels.put(SOSMode.FIRERESCUE, fireLabel);
        categoryLabels.put(SOSMode.SECURITY, securityLabel);
        activationTolerance = 16 * draggableView.getResources().getDisplayMetrics().density;

        this.touchSlop = ViewConfiguration
                .get(draggableView.getContext())
                .getScaledTouchSlop();
    }

    /**
     * Enables or disables emergency reporting gestures.
     *
     * <p>When reporting is disabled, the SOS button remains
     * stationary and cannot preview or activate emergency categories.
     *
     * <p>Rescue Beacon long-press detection remains available
     * during reporting cooldowns and suspensions.
     *
     * <p>Cancels an ongoing drag when reporting permissions change
     * to prevent accidental emergency category activation.
     *
     * <p>This method controls gesture availability only.
     * Authoritative reporting restrictions remain enforced by RCMS
     * and Firestore Security Rules.
     *
     * @param enabled True to allow emergency reporting gestures;
     *                false to restrict emergency reporting gestures.
     */
    public void setReportingEnabled(boolean enabled) {

        // Avoid interrupting gestures when the state has not changed.
        if (reportingEnabled == enabled) {
            return;
        }

        reportingEnabled = enabled;

        // Cancel an ongoing drag without interrupting a stationary
        // Rescue Beacon hold or independently running beacon playback.
        if (isTouchActive && isDragging) {

            cancelCurrentGesture();

        } else if (!enabled && !isTouchActive
                && positionInitialized) {

            // Restore the button if a position reset animation
            // was still running when reporting became restricted.
            draggableView.animate().cancel();

            resetPositionImmediate();
        }
    }

    /**
     * Determines whether emergency reporting gestures are enabled.
     *
     * <p>Does not represent Rescue Beacon availability or
     * authoritative server-side reporting permissions.
     *
     * @return True when emergency reporting gestures are enabled.
     */
    public boolean isReportingEnabled() {

        return reportingEnabled;
    }

    /**
     * Registers the touch listener responsible for handling
     * radial drag and long-press gestures.
     *
     * <p>Processes initial touch events, movement, emergency category
     * previews, gesture completion, and gesture cancellation.
     *
     * <p>An emergency category is activated only when reporting
     * gestures are enabled and the user releases the draggable
     * view within a label's activation region.
     *
     * <p>The Rescue Beacon remains available independently
     * of emergency reporting restrictions.
     */
    @SuppressLint("ClickableViewAccessibility")
    public void attach() {

        draggableView.setOnTouchListener((v, event) -> {

            switch (event.getActionMasked()) {

                case MotionEvent.ACTION_DOWN:

                    // Stop any existing position reset animation.
                    v.animate().cancel();

                    // Restore the layout-defined position before
                    // capturing the coordinates for a new gesture.
                    v.setTranslationX(0f);
                    v.setTranslationY(0f);

                    // Calculate touch offsets to prevent the view
                    // from jumping directly to the touch coordinates.
                    dX = v.getX() - event.getRawX();
                    dY = v.getY() - event.getRawY();

                    // Store the original position of the draggable view.
                    initialX = v.getX();
                    initialY = v.getY();
                    updateMaxDragRadius();

                    positionInitialized = true;

                    lastHoveredMode = null;

                    // Initialize the gesture state.
                    isTouchActive = true;
                    isDragging = false;
                    isBeaconTriggered = false;

                    // Monitor Rescue Beacon activation regardless
                    // of the current reporting restriction state.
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

                    // Prevent physical SOS button movement and
                    // emergency category previews during restrictions.
                    //
                    // This check occurs after touch slop detection
                    // so an attempted swipe cannot accidentally
                    // activate the Rescue Beacon.
                    if (!reportingEnabled) {

                        resetPositionImmediate();

                        lastHoveredMode = null;

                        return true;
                    }

                    // Restrict movement to the maximum drag radius
                    // while preserving the original drag direction.
                    if (distance > maxDragRadius) {

                        float scale = maxDragRadius / distance;

                        dx *= scale;
                        dy *= scale;
                    }

                    // Update the draggable view's position.
                    v.setX(initialX + dx);
                    v.setY(initialY + dy);

                    SOSMode currentMode = getModeAtPosition(dx, dy);
                    if (currentMode == null) {

                        lastHoveredMode = null;

                        listener.onNeutralZone();

                    } else {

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

                    // Prevent emergency category activation when
                    // reporting gestures are restricted.
                    if (!reportingEnabled) {

                        resetPositionImmediate();

                        isDragging = false;
                        lastHoveredMode = null;

                        listener.onNeutralZone();

                        return true;
                    }

                    SOSMode releasedMode = event.getActionMasked() == MotionEvent.ACTION_UP
                            && isDragging
                            ? getModeAtPosition(v.getX() - initialX, v.getY() - initialY)
                            : null;
                    if (releasedMode != null) {

                        // Restore the view before entering reporting mode.
                        resetPositionImmediate();

                        listener.onModeTriggered(releasedMode);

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
     * <p>Removes any previously scheduled activation before scheduling
     * a new callback to prevent duplicate beacon activation.
     *
     * <p>Notifies the activity to begin inward wave feedback.
     *
     * <p>Remains available during reporting cooldowns and suspensions.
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
     * <p>Called when the user releases the draggable view,
     * begins dragging, completes the hold, or cancels the current gesture.
     *
     * <p>Notifies the activity once to end inward wave feedback.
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
     * <p>Verifies that the touch gesture remains active and that
     * intentional dragging has not occurred.
     *
     * <p>Provides haptic feedback, restores the draggable view,
     * and notifies the calling activity of successful activation.
     *
     * <p>Does not check reportingEnabled because Rescue Beacon
     * functionality remains available to restricted reporters.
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

        // Restore the appropriate normal or restricted interface.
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
     * <p>Restores the draggable view and clears gesture state
     * to prevent unintended emergency activation.
     *
     * <p>May also be called by the activity when it enters
     * an inactive lifecycle state or when reporting access changes.
     *
     * <p>Does not stop independently running Rescue Beacon playback.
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
     * <p>Used when an emergency category or Rescue Beacon has been
     * successfully selected and an animated reset is unnecessary.
     *
     * <p>Also prevents physical displacement during reporting restrictions.
     */
    public void resetPositionImmediate() {

        // Avoid moving the view to uninitialized coordinates.
        if (!positionInitialized) {
            return;
        }

        draggableView.setX(initialX);
        draggableView.setY(initialY);
    }

    private void updateMaxDragRadius() {
        float centerX = initialX + draggableView.getWidth() / 2f;
        float centerY = initialY + draggableView.getHeight() / 2f;
        maxDragRadius = 0f;
        for (TextView label : categoryLabels.values()) {
            float targetX = label.getX() + label.getWidth() / 2f;
            float targetY = label.getY() + label.getHeight() / 2f;
            maxDragRadius = Math.max(maxDragRadius,
                    (float) Math.hypot(targetX - centerX, targetY - centerY));
        }
        maxDragRadius += activationTolerance;
    }

    private SOSMode getModeAtPosition(float dx, float dy) {
        SOSMode mode = getModeFromAngle(dx, dy);
        TextView label = categoryLabels.get(mode);
        Layout textLayout = label.getLayout();
        if (textLayout == null || textLayout.getLineCount() == 0) {
            return null;
        }

        // Compare the centers in parent coordinates. Use the text width because
        // the side label views stretch to fill the space beside the SOS button.
        float centerX = initialX + dx + draggableView.getWidth() / 2f;
        float centerY = initialY + dy + draggableView.getHeight() / 2f;
        float targetX = label.getX() + label.getWidth() / 2f;
        float targetY = label.getY() + label.getHeight() / 2f;
        float halfWidth = Math.min(textLayout.getLineWidth(0), label.getWidth()) / 2f;
        float halfHeight = textLayout.getHeight() / 2f;
        return Math.abs(centerX - targetX) <= halfWidth + activationTolerance
                && Math.abs(centerY - targetY) <= halfHeight + activationTolerance ? mode : null;
    }

    /**
     * Determines the emergency category associated with
     * a given drag direction.
     *
     * <p>Converts horizontal and vertical displacement into an angle
     * using atan2(), then divides the radial interface into
     * three 120-degree emergency selection zones.
     *
     * <p>Accounts for Android's coordinate system, where positive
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