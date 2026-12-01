package com.safesasti.app.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Custom view responsible for displaying Rescue Beacon
 * visual feedback around the central SOS button.
 *
 * Generates inward gray waves during a hold gesture and outward
 * red waves during distress audio playback.
 *
 * Operates independently of the draggable SOS button
 * to preserve its positioning and touch interactions.
 *
 * Animation activation and deactivation are controlled
 * externally according to the hold gesture and playback state.
 */
public class RescueBeaconWaveView extends View {

    /** Defines the direction and color of the visual feedback. */
    private enum WaveMode {
        ACTIVATING,
        PLAYING
    }

    // Current visual mode, independent of the audio service state.
    private WaveMode waveMode = WaveMode.PLAYING;

    // Duration of one inward wave cycle.
    private static final long ACTIVATION_DURATION_MS = 1500L;

    // Number of simultaneously animated circular waves.
    private static final int WAVE_COUNT = 3;

    // Duration of one complete outward wave cycle.
    private static final long ANIMATION_DURATION_MS = 1800L;

    // Initial radius corresponding to the 160dp SOS button.
    private static final float INITIAL_RADIUS_DP = 80f;

    // Thickness of each circular wave.
    private static final float STROKE_WIDTH_DP = 2f;

    // Maximum opacity of a newly generated wave.
    private static final int MAX_WAVE_ALPHA = 200;

    // Paint responsible for rendering circular waves.
    private final Paint wavePaint =
            new Paint(Paint.ANTI_ALIAS_FLAG);

    // Animator responsible for continuous wave movement.
    private ValueAnimator waveAnimator;

    // Current normalized animation progress between 0 and 1.
    private float animationProgress = 0f;

    // Indicates whether wave animation has been requested.
    private boolean isAnimating = false;

    /**
     * Initializes the wave view when created programmatically.
     *
     * @param context Application or activity context.
     */
    public RescueBeaconWaveView(Context context) {

        super(context);

        initialize();
    }

    /**
     * Initializes the wave view when inflated from an XML layout.
     *
     * @param context Application or activity context.
     * @param attrs Attributes supplied by the XML layout.
     */
    public RescueBeaconWaveView(
            Context context,
            @Nullable AttributeSet attrs
    ) {

        super(context, attrs);

        initialize();
    }

    /**
     * Initializes the wave view with XML attributes
     * and a default style.
     *
     * @param context Application or activity context.
     * @param attrs Attributes supplied by the XML layout.
     * @param defStyleAttr Default style attribute.
     */
    public RescueBeaconWaveView(
            Context context,
            @Nullable AttributeSet attrs,
            int defStyleAttr
    ) {

        super(context, attrs, defStyleAttr);

        initialize();
    }

    /**
     * Configures the paint and interaction properties
     * required for rendering Rescue Beacon waves.
     *
     * Disables touch interaction so the animation does
     * not interfere with the existing draggable SOS button.
     */
    private void initialize() {

        wavePaint.setColor(Color.RED);
        wavePaint.setStyle(Paint.Style.STROKE);
        wavePaint.setStrokeWidth(dpToPx(STROKE_WIDTH_DP));

        setClickable(false);
        setFocusable(false);

        setImportantForAccessibility(
                IMPORTANT_FOR_ACCESSIBILITY_NO
        );
    }

    /**
     * Activates the Rescue Beacon wave animation.
     *
     * Makes the view visible and starts continuous
     * wave expansion when the view is attached and visible.
     *
     * Repeated activation requests do not create
     * duplicate animation instances.
     */
    public void startAnimation() {
        startWaveAnimation(WaveMode.PLAYING);
    }

    /**
     * Displays inward light-gray waves while the SOS button is held.
     * The gesture controller remains responsible for the hold duration.
     */
    public void startActivationAnimation() {
        startWaveAnimation(WaveMode.ACTIVATING);
    }

    /**
     * Starts or switches the visual mode without duplicating animators.
     *
     * @param mode Requested direction and color of the waves.
     */
    private void startWaveAnimation(WaveMode mode) {

        if (isAnimating && waveMode == mode) {
            startAnimatorIfVisible();
            return;
        }

        // Reset the animation when switching between visual modes.
        cancelAnimator();
        waveMode = mode;
        animationProgress = 0f;
        isAnimating = true;

        setVisibility(VISIBLE);
        startAnimatorIfVisible();
        invalidate();
    }

    /**
     * Deactivates the Rescue Beacon wave animation.
     *
     * Cancels the active animator, resets animation progress,
     * and hides the view to restore the default SOS interface.
     */
    public void stopAnimation() {

        isAnimating = false;

        cancelAnimator();

        animationProgress = 0f;

        setVisibility(GONE);

        invalidate();
    }

    /**
     * Starts the wave animator when animation has been
     * requested and the view is currently visible.
     *
     * Prevents unnecessary rendering while the activity
     * is backgrounded or the view is detached.
     */
    private void startAnimatorIfVisible() {

        if (!isAnimating
                || !isAttachedToWindow()
                || !isShown()
                || getWindowVisibility() != VISIBLE
                || waveAnimator != null) {

            return;
        }

        // Generate continuous normalized animation progress.
        waveAnimator = ValueAnimator.ofFloat(0f, 1f);

        waveAnimator.setDuration(
                waveMode == WaveMode.ACTIVATING
                        ? ACTIVATION_DURATION_MS
                        : ANIMATION_DURATION_MS
        );

        waveAnimator.setRepeatCount(ValueAnimator.INFINITE);

        waveAnimator.setRepeatMode(ValueAnimator.RESTART);

        waveAnimator.setInterpolator(
                new LinearInterpolator()
        );

        // Redraw the circular waves whenever progress changes.
        waveAnimator.addUpdateListener(animator -> {

            animationProgress =
                    (float) animator.getAnimatedValue();

            invalidate();
        });

        waveAnimator.start();
    }

    /**
     * Cancels the active wave animator and clears its reference.
     *
     * Removes animation callbacks to prevent unnecessary
     * rendering and resource consumption.
     */
    private void cancelAnimator() {

        if (waveAnimator != null) {

            waveAnimator.removeAllUpdateListeners();

            waveAnimator.cancel();

            waveAnimator = null;
        }
    }

    /**
     * Renders inward or outward Rescue Beacon waves.
     *
     * Each wave receives a different animation phase,
     * allowing multiple circles to move simultaneously.
     *
     * Outward waves fade toward the outer boundary; inward
     * waves brighten as they approach the SOS button.
     *
     * @param canvas Canvas used to render the circular waves.
     */
    @Override
    protected void onDraw(@NonNull Canvas canvas) {

        super.onDraw(canvas);

        if (!isAnimating) {
            return;
        }

        // Determine the center of the animation view.
        float centerX = getWidth() / 2f;
        float centerY = getHeight() / 2f;

        // Begin expansion at the outer edge of the SOS button.
        float initialRadius = dpToPx(INITIAL_RADIUS_DP);

        // Keep the expanding waves inside the view boundaries.
        float maximumRadius =
                Math.min(getWidth(), getHeight()) / 2f
                        - wavePaint.getStrokeWidth();

        // Avoid drawing invalid circles when space is insufficient.
        if (maximumRadius <= initialRadius) {
            return;
        }

        // Determine the total available expansion distance.
        float expansionDistance =
                maximumRadius - initialRadius;

        for (int i = 0; i < WAVE_COUNT; i++) {

            // Offset each wave to create a continuous ripple effect.
            float phaseOffset = (float) i / WAVE_COUNT;

            float waveProgress =
                    (animationProgress + phaseOffset) % 1f;

            // Reverse the direction and opacity for activation feedback.
            boolean inward = waveMode == WaveMode.ACTIVATING;
            float radius = inward
                    ? maximumRadius - expansionDistance * waveProgress
                    : initialRadius + expansionDistance * waveProgress;

            int alpha = inward
                    ? (int) (40 + (MAX_WAVE_ALPHA - 40) * waveProgress)
                    : (int) (MAX_WAVE_ALPHA * (1f - waveProgress));

            wavePaint.setColor(inward ? Color.rgb(220, 220, 220) : Color.RED);
            wavePaint.setAlpha(alpha);

            // Render the current circular wave.
            canvas.drawCircle(
                    centerX,
                    centerY,
                    radius,
                    wavePaint
            );
        }
    }

    /**
     * Handles changes to the visibility of the view
     * or its containing layout.
     *
     * Suspends rendering when the SOS interface is hidden
     * and resumes rendering when it becomes visible again,
     * provided animation remains requested.
     *
     * @param changedView View whose visibility changed.
     * @param visibility Updated visibility state.
     */
    @Override
    protected void onVisibilityChanged(
            @NonNull View changedView,
            int visibility
    ) {

        super.onVisibilityChanged(changedView, visibility);

        if (visibility == VISIBLE && isShown()) {

            startAnimatorIfVisible();

        } else {

            cancelAnimator();
        }
    }

    /**
     * Handles changes to the containing window's visibility.
     *
     * Prevents continuous animation rendering when the
     * application is minimized or its window is hidden.
     *
     * Does not affect Rescue Beacon audio playback.
     *
     * @param visibility Updated window visibility state.
     */
    @Override
    protected void onWindowVisibilityChanged(int visibility) {

        super.onWindowVisibilityChanged(visibility);

        if (visibility == VISIBLE) {

            startAnimatorIfVisible();

        } else {

            cancelAnimator();
        }
    }

    /**
     * Resumes requested animation when the view becomes
     * attached to an active window.
     */
    @Override
    protected void onAttachedToWindow() {

        super.onAttachedToWindow();

        startAnimatorIfVisible();
    }

    /**
     * Releases animation resources when the view is detached.
     *
     * Prevents animation callbacks from continuing after
     * the containing activity or layout is destroyed.
     */
    @Override
    protected void onDetachedFromWindow() {

        cancelAnimator();

        super.onDetachedFromWindow();
    }

    /**
     * Determines whether wave animation has been requested.
     *
     * Does not represent the actual Rescue Beacon service state.
     *
     * @return True when visual animation is requested.
     */
    public boolean isAnimating() {

        return isAnimating;
    }

    /**
     * Converts density-independent pixels into physical pixels.
     *
     * Maintains consistent animation dimensions across
     * devices with different screen densities.
     *
     * @param dp Density-independent pixel value.
     * @return Equivalent physical pixel value.
     */
    private float dpToPx(float dp) {

        return dp * getResources()
                .getDisplayMetrics().density;
    }
}