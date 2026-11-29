package com.safesasti.app.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Arrays;

/**
 * Displays a live audio waveform using microphone amplitude samples.
 *
 * Maintains a fixed history of amplitude values and renders them
 * as rounded vertical bars across the available view width.
 *
 * This view is responsible only for waveform visualization.
 * Audio recording and amplitude sampling are handled separately
 * by the voice recording controller.
 */
public class AudioWaveformView extends View {

    // Waveform appearance and amplitude configuration.
    private static final int BAR_COUNT = 29;
    private static final int MAX_AMPLITUDE = 32767;
    private static final float MIN_BAR_HEIGHT_DP = 4f;
    private static final float BAR_WIDTH_DP = 3f;

    private static final int IDLE_COLOR = Color.GRAY;

    // Stores the most recent microphone amplitude samples.
    private final float[] amplitudes = new float[BAR_COUNT];

    // Paint used to render the waveform bars.
    private final Paint waveformPaint =
            new Paint(Paint.ANTI_ALIAS_FLAG);

    private int waveformColor = IDLE_COLOR;
    private boolean isActive = false;

    /**
     * Creates a waveform view programmatically.
     *
     * @param context Context used to initialize the view.
     */
    public AudioWaveformView(Context context) {

        this(context, null);
    }

    /**
     * Creates a waveform view from an XML layout.
     *
     * @param context Context used to initialize the view.
     * @param attrs Attributes supplied by the XML layout.
     */
    public AudioWaveformView(
            Context context,
            @Nullable AttributeSet attrs) {

        this(context, attrs, 0);
    }

    /**
     * Initializes the waveform view with its drawing configuration.
     *
     * @param context Context used to initialize the view.
     * @param attrs Attributes supplied by the XML layout.
     * @param defStyleAttr Default style attribute.
     */
    public AudioWaveformView(
            Context context,
            @Nullable AttributeSet attrs,
            int defStyleAttr) {

        super(context, attrs, defStyleAttr);

        waveformPaint.setColor(IDLE_COLOR);
        waveformPaint.setStrokeCap(Paint.Cap.ROUND);
        waveformPaint.setStrokeWidth(dpToPx(BAR_WIDTH_DP));
    }

    /**
     * Sets the waveform color associated with the selected
     * emergency category.
     *
     * The configured color is displayed while recording is active.
     *
     * @param color Emergency category accent color.
     */
    public void setWaveformColor(int color) {

        waveformColor = color;
        invalidate();
    }

    /**
     * Updates the waveform's recording state.
     *
     * Active waveforms use the selected emergency category color,
     * while inactive waveforms use a neutral gray color.
     *
     * @param active True when voice recording is active.
     */
    public void setActive(boolean active) {

        isActive = active;
        invalidate();
    }

    /**
     * Adds a microphone amplitude sample to the waveform history.
     *
     * Shifts previous samples toward the left and places the newest
     * sample at the rightmost position.
     *
     * Amplitude values are normalized before rendering.
     * A square-root transformation improves the visibility
     * of quieter voice recordings.
     *
     * Must be called from the main UI thread.
     *
     * @param amplitude Raw amplitude obtained from MediaRecorder.
     */
    public void addAmplitude(int amplitude) {

        if (!isActive) {
            return;
        }

        // Restrict amplitude to its supported range.
        int clampedAmplitude = Math.max(
                0,
                Math.min(amplitude, MAX_AMPLITUDE)
        );

        // Normalize the amplitude to a value between zero and one.
        float normalizedAmplitude =
                (float) clampedAmplitude / MAX_AMPLITUDE;

        // Improve the visibility of lower microphone amplitudes.
        float scaledAmplitude =
                (float) Math.sqrt(normalizedAmplitude);

        // Shift existing samples toward the left.
        System.arraycopy(
                amplitudes,
                1,
                amplitudes,
                0,
                BAR_COUNT - 1
        );

        // Insert the newest sample at the end of the history.
        amplitudes[BAR_COUNT - 1] = scaledAmplitude;

        invalidate();
    }

    /**
     * Restores the waveform to its default inactive appearance.
     *
     * Clears all amplitude samples while preserving the configured
     * emergency category color for subsequent recordings.
     */
    public void reset() {

        Arrays.fill(amplitudes, 0f);

        isActive = false;

        invalidate();
    }

    /**
     * Draws the waveform as evenly spaced vertical bars.
     *
     * Each bar is centered vertically and scaled according
     * to its corresponding normalized amplitude value.
     *
     * @param canvas Canvas used to render the waveform.
     */
    @Override
    protected void onDraw(@NonNull Canvas canvas) {

        super.onDraw(canvas);

        float availableWidth =
                getWidth() - getPaddingLeft() - getPaddingRight();

        float availableHeight =
                getHeight() - getPaddingTop() - getPaddingBottom();

        if (availableWidth <= 0 || availableHeight <= 0) {
            return;
        }

        // Select the appropriate waveform color.
        waveformPaint.setColor(
                isActive ? waveformColor : IDLE_COLOR
        );

        // Calculate the spacing and vertical center of the bars.
        float spacing = availableWidth / BAR_COUNT;

        float centerY =
                getPaddingTop() + availableHeight / 2f;

        float minBarHeight = dpToPx(MIN_BAR_HEIGHT_DP);

        // Account for rounded stroke caps within the view bounds.
        float maxBarHeight = Math.max(
                0f,
                availableHeight - waveformPaint.getStrokeWidth()
        );

        minBarHeight = Math.min(minBarHeight, maxBarHeight);

        for (int i = 0; i < BAR_COUNT; i++) {

            // Position each bar within its allocated horizontal space.
            float x = getPaddingLeft()
                    + spacing * i
                    + spacing / 2f;

            // Scale the bar height according to the stored amplitude.
            float barHeight = minBarHeight
                    + amplitudes[i]
                    * (maxBarHeight - minBarHeight);

            float halfHeight = barHeight / 2f;

            canvas.drawLine(
                    x,
                    centerY - halfHeight,
                    x,
                    centerY + halfHeight,
                    waveformPaint
            );
        }
    }

    /**
     * Converts density-independent pixels into physical pixels.
     *
     * Maintains consistent waveform dimensions across devices
     * with different screen densities.
     *
     * @param dp Dimension in density-independent pixels.
     * @return Equivalent dimension in physical pixels.
     */
    private float dpToPx(float dp) {

        return dp * getResources()
                .getDisplayMetrics().density;
    }
}