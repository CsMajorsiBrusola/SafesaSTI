package com.safesasti.app.audio;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.CountDownTimer;
import android.util.Log;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import com.safesasti.app.R;

import java.io.File;
import java.io.IOException;

/**
 * Manages voice recording for emergency reports.
 *
 * Responsible for microphone permission validation, audio recording,
 * countdown management, recording status updates, and temporary
 * audio file management.
 *
 * Records audio in AAC format using an MPEG-4 container and stores
 * recordings in the application's private cache directory.
 */
public class VoiceRecorderController {

    private static final String TAG = "VoiceRecorder";

    /**
     * Notifies the calling activity when a voice recording
     * has been successfully completed.
     */
    public interface RecordingListener {

        /**
         * Called after recording finishes and the resulting
         * audio file passes basic file validation.
         */
        void onRecordingFinished();
    }

    // Recording interface components and configuration.
    private final ImageButton btnRecord;
    private final TextView tvRecordStatus;
    private final long maxDurationMillis;
    private final RecordingListener listener;
    private final Context context;

    // Components responsible for audio recording and countdown management.
    private MediaRecorder recorder;
    private CountDownTimer countDownTimer;

    // Tracks the current recording state and completion status.
    private boolean isRecording = false;
    private boolean hasRecorded = false;

    // Reference to the temporary recording in private application storage.
    private File audioFile;

    /**
     * Initializes the voice recording controller with its required
     * UI components, recording duration, and completion callback.
     *
     * @param btnRecord Button used to initiate voice recording.
     * @param tvRecordStatus TextView displaying recording status.
     * @param maxDurationMillis Maximum recording duration in milliseconds.
     * @param listener Callback invoked after successful recording.
     */
    public VoiceRecorderController(
            ImageButton btnRecord,
            TextView tvRecordStatus,
            long maxDurationMillis,
            RecordingListener listener) {

        this.btnRecord = btnRecord;
        this.tvRecordStatus = tvRecordStatus;
        this.maxDurationMillis = maxDurationMillis;
        this.listener = listener;
        this.context = btnRecord.getContext();
    }

    /**
     * Registers the recording button's click listener.
     *
     * Prevents another recording from starting while
     * an existing recording is in progress.
     */
    public void attach() {

        btnRecord.setOnClickListener(v -> {

            if (!isRecording) {
                startTimedRecording();
            }
        });
    }

    /**
     * Starts a timed voice recording after validating
     * microphone permission.
     *
     * Removes previous recordings, initializes the audio recorder,
     * updates the recording interface, and starts the countdown timer.
     *
     * Recording automatically finishes when the timer expires.
     */
    @SuppressLint("SetTextI18n")
    private void startTimedRecording() {

        // Ensure microphone access has already been granted.
        if (context.checkSelfPermission(
                Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {

            Toast.makeText(
                    context,
                    "Microphone permission is required.",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        // Remove the previous recording before creating another.
        hasRecorded = false;
        deleteAudioFile();

        try {

            startAudioRecording();

        } catch (IOException | RuntimeException e) {

            Log.e(TAG, "Unable to start recording", e);

            // Release partially initialized resources and files.
            releaseRecorder();
            deleteAudioFile();

            tvRecordStatus.setText("Unable to start recording");

            return;
        }

        isRecording = true;

        // Disable the recording button to prevent overlapping recordings.
        btnRecord.setEnabled(false);
        btnRecord.setBackgroundResource(R.drawable.bg_circle_red);

        // Remove any existing countdown before starting another.
        cancelTimer();

        countDownTimer = new CountDownTimer(
                maxDurationMillis, 1000) {

            /**
             * Updates the recording countdown every second.
             *
             * @param millisUntilFinished Remaining recording duration.
             */
            @Override
            public void onTick(long millisUntilFinished) {

                // Round up to display the remaining whole seconds.
                long secondsLeft =
                        (millisUntilFinished + 999) / 1000;

                tvRecordStatus.setText(
                        "Recording voice message... "
                                + secondsLeft + "s"
                );
            }

            /**
             * Automatically finalizes the recording when
             * the configured recording duration expires.
             */
            @Override
            public void onFinish() {

                finishRecording();
            }

        }.start();
    }

    /**
     * Creates a temporary audio file and configures MediaRecorder
     * to capture audio from the device's microphone.
     *
     * Recording configuration:
     * - Container: MPEG-4 (.m4a)
     * - Audio encoder: AAC
     * - Channels: Mono
     * - Bitrate: 64 kbps
     * - Sampling rate: 44.1 kHz
     *
     * @throws IOException If file creation or recorder preparation fails.
     */
    private void startAudioRecording() throws IOException {

        // Create the recording file inside private application storage.
        createAudioFile();

        // Use the appropriate MediaRecorder constructor
        // according to the device's Android version.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {

            recorder = new MediaRecorder(context);

        } else {

            recorder = new MediaRecorder();
        }

        // Capture audio using the device's microphone.
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC);

        // Configure the MPEG-4 container and AAC audio encoder.
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);

        // Use mono audio to reduce recording size.
        recorder.setAudioChannels(1);

        // Balance voice recording quality and storage requirements.
        recorder.setAudioEncodingBitRate(64000);
        recorder.setAudioSamplingRate(44100);

        // Write the encoded audio directly to the temporary file.
        recorder.setOutputFile(audioFile.getAbsolutePath());

        // Prepare the recorder before starting audio capture.
        recorder.prepare();
        recorder.start();
    }

    /**
     * Finalizes the active voice recording.
     *
     * Stops the countdown and audio recorder, releases recording
     * resources, validates the resulting file, and updates the UI.
     *
     * Notifies the recording listener only when the recording
     * has completed successfully.
     *
     * Can be triggered manually or automatically by the countdown timer.
     */
    @SuppressLint("SetTextI18n")
    public void finishRecording() {

        // Ignore repeated calls when no recording is active.
        if (!isRecording) {
            return;
        }

        cancelTimer();

        isRecording = false;
        boolean success = false;

        try {

            // Finalize the audio file and its container metadata.
            recorder.stop();
            success = true;

        } catch (RuntimeException e) {

            Log.e(TAG, "Unable to finish recording", e);

        } finally {

            // Release recorder resources regardless of the result.
            releaseRecorder();
        }

        // Verify that recording stopped successfully and produced
        // an existing, non-empty audio file.
        success = success
                && audioFile != null
                && audioFile.exists()
                && audioFile.length() > 0;

        // Restore the recording button to its inactive appearance.
        btnRecord.setEnabled(true);
        btnRecord.setBackgroundResource(R.drawable.bg_circle_gray);

        hasRecorded = success;

        if (success) {

            tvRecordStatus.setText("Voice Message Recorded");

            // Notify the activity that the recording is ready
            // for emergency report submission.
            if (listener != null) {

                listener.onRecordingFinished();
            }

        } else {

            // Remove incomplete or unsuccessful recordings.
            deleteAudioFile();

            tvRecordStatus.setText(
                    "Recording failed. Please try again."
            );
        }
    }

    /**
     * Resets the recording controller to its default state.
     *
     * Cancels the countdown, stops any active recording,
     * releases recorder resources, and deletes the temporary audio file.
     *
     * Unlike finishRecording(), this method does not invoke
     * the recording completion callback.
     *
     * Used when cancelling a report, returning to idle,
     * or destroying the activity.
     */
    @SuppressLint("SetTextI18n")
    public void reset() {

        cancelTimer();

        // Stop any active recording without triggering submission.
        if (isRecording) {

            try {

                if (recorder != null) {

                    recorder.stop();
                }

            } catch (RuntimeException e) {

                Log.e(TAG, "Recording cancelled", e);
            }
        }

        releaseRecorder();

        // Remove both completed and incomplete temporary recordings.
        deleteAudioFile();

        // Clear the recording state.
        isRecording = false;
        hasRecorded = false;

        // Restore the default recording interface.
        btnRecord.setEnabled(true);
        btnRecord.setBackgroundResource(R.drawable.bg_circle_gray);

        tvRecordStatus.setText("Tap icon to record voice message");
    }

    /**
     * Cancels the active countdown timer and clears its reference.
     *
     * Prevents countdown callbacks from continuing after
     * recording completion, cancellation, or controller reset.
     */
    private void cancelTimer() {

        if (countDownTimer != null) {

            countDownTimer.cancel();
            countDownTimer = null;
        }
    }

    /**
     * Determines whether a successfully completed recording
     * is still available in private application storage.
     *
     * Performs basic file validation without decoding the audio.
     *
     * @return True if a completed, non-empty recording exists.
     */
    public boolean hasRecordedAudio() {

        return hasRecorded
                && audioFile != null
                && audioFile.exists()
                && audioFile.length() > 0;
    }

    /**
     * Determines whether voice recording is currently active.
     *
     * @return True if the controller is recording audio.
     */
    public boolean isRecording() {

        return isRecording;
    }

    /**
     * Retrieves the completed temporary audio file for submission.
     *
     * Returns null if no completed recording is available.
     *
     * @return Completed audio file or null.
     */
    public File getAudioFile() {

        return hasRecordedAudio() ? audioFile : null;
    }

    /**
     * Creates a uniquely named temporary audio file inside
     * the application's private cache directory.
     *
     * Recordings are stored in the sos_audio subdirectory
     * using the SOS_ filename prefix and .m4a extension.
     *
     * Private cache storage avoids exposing recordings
     * through ordinary shared storage access.
     *
     * @throws IOException If directory or file creation fails.
     */
    private void createAudioFile() throws IOException {

        File audioDirectory = new File(
                context.getCacheDir(),
                "sos_audio"
        );

        // Create the recording directory if it does not exist.
        if (!audioDirectory.isDirectory()
                && !audioDirectory.mkdirs()) {

            throw new IOException(
                    "Unable to create audio directory"
            );
        }

        // Generate a unique filename to avoid recording conflicts.
        audioFile = File.createTempFile(
                "SOS_",
                ".m4a",
                audioDirectory
        );
    }

    /**
     * Releases the MediaRecorder instance and its associated
     * microphone and recording resources.
     *
     * Clears the recorder reference even if releasing it fails.
     */
    private void releaseRecorder() {

        if (recorder != null) {

            try {

                recorder.release();

            } catch (RuntimeException e) {

                Log.e(TAG, "Unable to release recorder", e);

            } finally {

                recorder = null;
            }
        }
    }

    /**
     * Attempts to delete the current temporary audio file
     * and clears its reference.
     *
     * Used to remove previous, canceled, failed, or already
     * submitted recordings from local application storage.
     */
    private void deleteAudioFile() {

        if (audioFile != null) {

            // Retain a warning if the temporary file cannot be deleted.
            if (audioFile.exists() && !audioFile.delete()) {

                Log.w(TAG, "Unable to delete audio file");
            }

            audioFile = null;
        }
    }
}
