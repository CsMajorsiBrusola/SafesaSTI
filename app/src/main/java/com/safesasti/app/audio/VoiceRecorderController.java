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
import com.safesasti.app.ui.AudioWaveformView;
import com.safesasti.app.R;
import com.safesasti.app.model.ReportAudio;

import java.util.Locale;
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

    // Interval between microphone amplitude samples.
    private static final long SAMPLE_INTERVAL_MS = 80;

    // Minimum recording duration required before submission is permitted.
    private static final long MIN_RECORDING_DURATION_MS = 1_000;

    /**
     * Notifies the calling activity of recording state changes
     * and automatic report submission requests.
     *
     * Allows the activity to manage submission button availability
     * without directly controlling the audio recording process.
     */
    public interface RecordingListener {

        /**
         * Called when the recording state changes and the
         * availability of report submission needs to be updated.
         *
         * @param canSubmit True when recording can be finalized
         *                  or a completed audio file is available.
         */
        void onSubmissionAvailabilityChanged(boolean canSubmit);

        /**
         * Called when automatic submission is requested and
         * the resulting audio file passes basic file validation.
         */
        void onRecordingFinished();
    }

    // Recording interface components and configuration.
    private final ImageButton btnRecord;
    private final TextView tvRecordStatus;
    private final TextView tvRecordingTimer;
    private final AudioWaveformView audioWaveform;
    private final long maxDurationMillis;
    private final RecordingListener listener;
    private final Context context;
    private final boolean autoSubmit;
    private Runnable recordingStateChanged;

    // Components responsible for audio recording and countdown management.
    private MediaRecorder recorder;
    private CountDownTimer countDownTimer;

    // Tracks the current recording state and completion status.
    private boolean isRecording = false;
    private boolean hasRecorded = false;

    // Tracks whether the current recording has reached
    // the minimum duration required for submission.
    private boolean canSubmit = false;

    // Reference to the temporary recording in private application storage.
    private File audioFile;

    /**
     * Initializes the voice recording controller with its required
     * UI components, recording duration, and completion callback.
     *
     * @param btnRecord Button used to start or stop voice recording.
     * @param tvRecordStatus TextView displaying recording errors.
     * @param tvRecordingTimer TextView displaying elapsed recording time.
     * @param audioWaveform View displaying live microphone amplitude.
     * @param maxDurationMillis Maximum recording duration in milliseconds.
     * @param listener Callback for submission availability changes
     *                 and automatic report submission requests.
     */
    public VoiceRecorderController(
            ImageButton btnRecord,
            TextView tvRecordStatus,
            TextView tvRecordingTimer,
            AudioWaveformView audioWaveform,
            long maxDurationMillis,
            RecordingListener listener) {
        this(btnRecord, tvRecordStatus, tvRecordingTimer, audioWaveform, maxDurationMillis,
                listener, true);
    }

    public VoiceRecorderController(
            ImageButton btnRecord,
            TextView tvRecordStatus,
            TextView tvRecordingTimer,
            AudioWaveformView audioWaveform,
            long maxDurationMillis,
            RecordingListener listener,
            boolean autoSubmit) {
        this.btnRecord = btnRecord;
        this.tvRecordStatus = tvRecordStatus;
        this.tvRecordingTimer = tvRecordingTimer;
        this.audioWaveform = audioWaveform;
        this.maxDurationMillis = maxDurationMillis;
        this.listener = listener;
        this.context = btnRecord.getContext();
        this.autoSubmit = autoSubmit;
    }

    /**
     * Registers the recording button's click listener.
     *
     * Starts a new voice recording when inactive and finalizes
     * the recording according to the configured submission mode when active.
     */
    public void attach() {
        attach(null, null);
    }

    public void attach(Runnable requestMicrophonePermission, Runnable recordingStateChanged) {
        this.recordingStateChanged = recordingStateChanged;
        btnRecord.setOnClickListener(v -> {

            if (isRecording) {

                finishRecording(autoSubmit);

            } else if (requestMicrophonePermission != null
                    && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) {
                requestMicrophonePermission.run();
            } else {

                startTimedRecording();
            }
        });
    }

    /**
     * Updates the recording button icon according to
     * the current recording state.
     *
     * Preserves the emergency category's background and icon
     * tint while updating the drawable and accessibility description.
     *
     * @param recording True when voice recording is active.
     */
    private void updateRecordingIcon(boolean recording) {

        if (recording) {

            btnRecord.setImageResource(R.drawable.ic_stop);
            btnRecord.setContentDescription("Stop recording");

        } else {

            btnRecord.setImageResource(R.drawable.ic_microphone);
            btnRecord.setContentDescription("Record voice message");
        }
    }

    /**
     * Updates report submission availability and notifies
     * the calling activity when the availability changes.
     *
     * Prevents redundant callbacks during repeated timer updates.
     *
     * @param available True when report submission is permitted.
     */
    private void updateSubmissionAvailability(boolean available) {

        // Ignore repeated updates with the same availability.
        if (canSubmit == available) {
            return;
        }

        canSubmit = available;

        // Notify the activity of the updated submission availability.
        if (listener != null) {

            listener.onSubmissionAvailabilityChanged(canSubmit);
        }
    }

    /**
     * Starts a timed voice recording after validating
     * microphone permission.
     *
     * Removes previous recordings, initializes the audio recorder,
     * activates the waveform, and starts the recording timer.
     *
     * Recording automatically finishes when the configured
     * maximum duration expires.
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

        // Disable submission until sufficient audio has been captured.
        updateSubmissionAvailability(false);

        // Remove the previous recording before creating another.
        hasRecorded = false;
        deleteAudioFile();

        // Restore the timer and waveform before starting a recording.
        updateRecordingTimer(0);
        audioWaveform.reset();

        // Clear previous recording errors.
        tvRecordStatus.setText("");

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

        // Display the stop icon while voice recording is active.
        updateRecordingIcon(true);

        // Temporarily disable manual stopping until the minimum
        // recording duration has been reached.
        btnRecord.setEnabled(false);

        // Activate the live waveform.
        audioWaveform.setActive(true);

        // Remove any existing countdown before starting another.
        cancelTimer();

        countDownTimer = new CountDownTimer(
                maxDurationMillis,
                SAMPLE_INTERVAL_MS) {

            /**
             * Updates the elapsed recording time, samples microphone
             * amplitude, and enables submission once the minimum
             * recording duration has been reached.
             *
             * @param millisUntilFinished Remaining recording duration.
             */
            @Override
            public void onTick(long millisUntilFinished) {

                if (!isRecording) {
                    return;
                }

                // Calculate elapsed time from the remaining duration.
                long elapsedMillis =
                        maxDurationMillis - millisUntilFinished;

                updateRecordingTimer(elapsedMillis);

                // Retrieve the latest microphone amplitude.
                sampleAudioAmplitude();

                // Enable manual stopping and submission once sufficient
                // recording time has elapsed.
                if (elapsedMillis >= MIN_RECORDING_DURATION_MS
                        && !canSubmit) {

                    btnRecord.setEnabled(true);
                    updateSubmissionAvailability(true);
                }
            }

            /**
             * Finalizes the recording when the configured maximum duration expires.
             */
            @Override
            public void onFinish() {

                if (!isRecording) {
                    return;
                }

                // Display the maximum elapsed recording duration.
                updateRecordingTimer(maxDurationMillis);

                // Ensure finalization is permitted even if intermediate
                // countdown updates were delayed.
                updateSubmissionAvailability(true);

                finishRecording(autoSubmit);
            }

        }.start();
        notifyRecordingStateChanged();
    }

    /**
     * Updates the recording timer using the elapsed recording duration.
     *
     * Formats the elapsed time as minutes and seconds (MM:SS).
     *
     * @param elapsedMillis Elapsed recording duration in milliseconds.
     */
    private void updateRecordingTimer(long elapsedMillis) {

        long totalSeconds = Math.max(0, elapsedMillis) / 1000;

        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;

        String formattedTime = String.format(
                Locale.US,
                "%02d:%02d",
                minutes,
                seconds
        );

        tvRecordingTimer.setText(formattedTime);
    }

    /**
     * Retrieves the latest microphone amplitude from MediaRecorder
     * and forwards it to the live waveform view.
     *
     * Amplitude sampling is performed only while recording is active.
     * Sampling failures do not interrupt the emergency voice recording.
     */
    private void sampleAudioAmplitude() {

        if (!isRecording || recorder == null) {
            return;
        }

        try {

            int amplitude = recorder.getMaxAmplitude();

            audioWaveform.addAmplitude(amplitude);

        } catch (RuntimeException e) {

            Log.w(TAG, "Unable to sample audio amplitude", e);
        }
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

        if (!autoSubmit) {
            recorder.setMaxDuration((int) maxDurationMillis);
            recorder.setMaxFileSize(ReportAudio.MAX_AUDIO_SIZE_BYTES);
            recorder.setOnInfoListener((source, what, extra) -> {
                if (source == recorder && isRecording
                        && (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED
                        || what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED)) {
                    finishRecording(false);
                }
            });
        }

        // Write the encoded audio directly to the temporary file.
        recorder.setOutputFile(audioFile.getAbsolutePath());

        // Prepare the recorder before starting audio capture.
        recorder.prepare();
        recorder.start();
    }

    /**
     * Finalizes the active voice recording without triggering
     * automatic report submission.
     *
     * Used when the calling activity needs to finalize the
     * recording before submitting an emergency report.
     */
    public void finishRecording() {

        finishRecording(false);
    }

    /**
     * Finalizes the active voice recording.
     *
     * Stops the countdown and audio recorder, releases recording
     * resources, validates the resulting file, and updates the UI.
     *
     * Notifies the recording listener only when the recording
     * has completed successfully and automatic submission is requested.
     *
     * @param autoSubmit True to trigger automatic report submission
     *                   after successful recording completion.
     */
    @SuppressLint("SetTextI18n")
    private void finishRecording(boolean autoSubmit) {

        // Ignore repeated calls when no recording is active.
        if (!isRecording) {
            return;
        }

        // Prevent premature finalization before the minimum
        // recording duration has been reached.
        if (!canSubmit) {
            return;
        }

        cancelTimer();

        // Stop waveform updates when recording finishes.
        audioWaveform.setActive(false);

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

        // Restore the microphone icon and recording button interaction.
        updateRecordingIcon(false);
        btnRecord.setEnabled(true);

        hasRecorded = success;

        // Permit submission only if the finalized audio file is valid.
        updateSubmissionAvailability(success);

        if (success) {

            // Clear recording errors after successful completion.
            tvRecordStatus.setText("");

            // Notify the activity only when automatic submission is requested.
            if (autoSubmit && listener != null) {

                listener.onRecordingFinished();
            }

        } else {

            // Remove incomplete or unsuccessful recordings.
            deleteAudioFile();

            tvRecordStatus.setText(
                    "Recording failed. Please try again."
            );
        }
        notifyRecordingStateChanged();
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

        // Clear the recording state and submission availability.
        isRecording = false;
        hasRecorded = false;
        updateSubmissionAvailability(false);

        // Restore the default recording icon and button interaction.
        updateRecordingIcon(false);
        btnRecord.setEnabled(true);

        // Reset the elapsed recording time and waveform history.
        updateRecordingTimer(0);
        audioWaveform.reset();

        // Clear any previous recording errors.
        tvRecordStatus.setText("");
        notifyRecordingStateChanged();
    }

    private void notifyRecordingStateChanged() {
        if (recordingStateChanged != null) {
            recordingStateChanged.run();
        }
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
     * Determines whether the current recording is ready
     * for report submission.
     *
     * Returns true when an active recording has reached
     * the minimum duration or a valid completed recording
     * is available for submission.
     *
     * @return True if report submission is permitted.
     */
    public boolean canSubmitReport() {

        return canSubmit
                && (isRecording || hasRecordedAudio());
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
