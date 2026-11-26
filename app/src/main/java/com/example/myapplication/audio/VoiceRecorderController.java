
package com.example.myapplication.audio;

import android.annotation.SuppressLint;
import android.os.CountDownTimer;
import android.widget.ImageButton;
import android.widget.TextView;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import java.io.IOException;
import com.example.myapplication.R;

// ADDED: Imports required for actual audio recording
import android.media.MediaRecorder;
import android.os.Build;
import android.Manifest;
import android.content.pm.PackageManager;
import android.widget.Toast;
import android.util.Log;

public class VoiceRecorderController {

    public interface RecordingListener {
        void onRecordingFinished();
    }

    private final ImageButton btnRecord;
    private final TextView tvRecordStatus;
    private final long maxDurationMillis;
    private final RecordingListener listener;

    // ADDED: Context for accessing Android services
    private final Context context;

    // ADDED: Responsible for recording microphone audio
    private MediaRecorder recorder;

    private CountDownTimer countDownTimer;
    private boolean isRecording = false;
    private boolean hasRecorded = false;

    private Uri audioUri;
    private ParcelFileDescriptor audioDescriptor;

    public VoiceRecorderController(
            ImageButton btnRecord,
            TextView tvRecordStatus,
            long maxDurationMillis,
            RecordingListener listener) {

        this.btnRecord = btnRecord;
        this.tvRecordStatus = tvRecordStatus;
        this.maxDurationMillis = maxDurationMillis;
        this.listener = listener;

        // ADDED: Obtain context from the record button
        this.context = btnRecord.getContext();
    }

    public void attach() {
        btnRecord.setOnClickListener(v -> {
            if (!isRecording) {
                startTimedRecording();
            }
        });
    }

    @SuppressLint("SetTextI18n")
    private void startTimedRecording() {

        // ADDED: MediaStore storage requires Android 10+
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            Toast.makeText(context,
                    "Android 10 or higher is required.",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        // ADDED: Check microphone permission
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {

            Toast.makeText(context,
                    "Microphone permission is required.",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        hasRecorded = false;
        audioUri = null;

        // ADDED: Start actual audio recording
        try {
            startAudioRecording();
        } catch (IOException | RuntimeException e) {

            Log.e("VoiceRecorder", "Unable to start recording", e);

            releaseRecorder();
            deleteIncompleteRecording();

            tvRecordStatus.setText("Unable to start recording");
            return;
        }

        isRecording = true;

        btnRecord.setEnabled(false);
        btnRecord.setBackgroundResource(R.drawable.bg_circle_red);

        cancelTimer();

        countDownTimer = new CountDownTimer(maxDurationMillis, 1000) {

            @Override
            public void onTick(long millisUntilFinished) {

                long secondsLeft = (millisUntilFinished + 999) / 1000;

                tvRecordStatus.setText(
                        "Recording voice message... " + secondsLeft + "s"
                );
            }

            @Override
            public void onFinish() {

                // MODIFIED: Use a separate method to finish recording
                finishRecording();
            }

        }.start();
    }

    // ADDED: Configure and start the actual microphone recorder
    private void startAudioRecording() throws IOException {

        createAudioFile(context);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            recorder = new MediaRecorder(context);
        } else {
            recorder = new MediaRecorder();
        }

        // Use the phone's microphone
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC);

        // Save the recording in MPEG-4 format
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);

        // Use AAC audio compression
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);

        // Mono audio to reduce file size
        recorder.setAudioChannels(1);

        recorder.setAudioEncodingBitRate(64000);
        recorder.setAudioSamplingRate(44100);

        // Connect the recorder to the created audio file
        recorder.setOutputFile(audioDescriptor.getFileDescriptor());

        recorder.prepare();
        recorder.start();
    }

    // ADDED: Can be called by the countdown or Send button
    @SuppressLint("SetTextI18n")
    public void finishRecording() {

        // Prevent stopping an already completed recording
        if (!isRecording) {
            return;
        }

        cancelTimer();

        isRecording = false;
        boolean success = false;

        try {

            // Stop recording and finalize the audio
            recorder.stop();
            success = true;

        } catch (RuntimeException e) {

            Log.e("VoiceRecorder", "Unable to finish recording", e);

        } finally {

            // Release microphone and file resources
            releaseRecorder();
        }

        // Make the completed recording visible in File Manager
        if (success && audioUri != null) {

            try {
                ContentValues values = new ContentValues();

                values.put(MediaStore.Audio.Media.IS_PENDING, 0);

                success = context.getContentResolver().update(
                        audioUri, values, null, null
                ) > 0;

            } catch (RuntimeException e) {

                Log.e("VoiceRecorder", "Unable to save recording", e);
                success = false;
            }

        } else {
            success = false;
        }

        btnRecord.setEnabled(true);
        btnRecord.setBackgroundResource(R.drawable.bg_circle_gray);

        hasRecorded = success;

        if (success) {

            tvRecordStatus.setText("Voice Message Recorded ✓");

            Toast.makeText(context,
                    "Recording saved in Music/SOS",
                    Toast.LENGTH_SHORT).show();

            if (listener != null) {
                listener.onRecordingFinished();
            }

        } else {

            // Remove corrupted or incomplete recordings
            deleteIncompleteRecording();

            tvRecordStatus.setText("Recording failed. Please try again.");
        }
    }

    @SuppressLint("SetTextI18n")
    public void reset() {

        cancelTimer();

        // ADDED: Cancel unfinished audio recording
        if (isRecording) {

            try {
                if (recorder != null) {
                    recorder.stop();
                }
            } catch (RuntimeException e) {
                Log.e("VoiceRecorder", "Recording cancelled", e);
            }

            releaseRecorder();
            deleteIncompleteRecording();
        }

        isRecording = false;
        hasRecorded = false;
        audioUri = null;

        btnRecord.setEnabled(true);
        btnRecord.setBackgroundResource(R.drawable.bg_circle_gray);

        tvRecordStatus.setText("Tap icon to record voice message");
    }

    private void cancelTimer() {

        if (countDownTimer != null) {
            countDownTimer.cancel();
            countDownTimer = null;
        }
    }

    public boolean hasRecordedAudio() {
        return hasRecorded;
    }

    // ADDED: Check whether recording is currently ongoing
    public boolean isRecording() {
        return isRecording;
    }

    // ADDED: Retrieve the saved audio for future Firebase uploads
    public Uri getAudioUri() {
        return hasRecorded ? audioUri : null;
    }

    private void createAudioFile(Context context) throws IOException {

        ContentValues values = new ContentValues();

        values.put(
                MediaStore.Audio.Media.DISPLAY_NAME,
                "SOS_" + System.currentTimeMillis() + ".m4a"
        );

        values.put(
                MediaStore.Audio.Media.MIME_TYPE,
                "audio/mp4"
        );

        values.put(
                MediaStore.Audio.Media.RELATIVE_PATH,
                Environment.DIRECTORY_MUSIC + "/SOS"
        );

        // ADDED: Hide the file until recording is completed
        values.put(MediaStore.Audio.Media.IS_PENDING, 1);

        audioUri = context.getContentResolver().insert(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                values
        );

        if (audioUri == null) {
            throw new IOException("Unable to create audio file");
        }

        audioDescriptor = context.getContentResolver()
                .openFileDescriptor(audioUri, "w");

        if (audioDescriptor == null) {
            throw new IOException("Unable to open audio file");
        }
    }

    // ADDED: Release microphone and file resources
    private void releaseRecorder() {

        if (recorder != null) {
            recorder.release();
            recorder = null;
        }

        if (audioDescriptor != null) {

            try {
                audioDescriptor.close();
            } catch (IOException e) {
                Log.e("VoiceRecorder", "Unable to close audio file", e);
            }

            audioDescriptor = null;
        }
    }

    // ADDED: Delete incomplete or failed recordings
    private void deleteIncompleteRecording() {

        if (audioUri != null) {

            try {
                context.getContentResolver().delete(
                        audioUri, null, null
                );
            } catch (RuntimeException e) {
                Log.e("VoiceRecorder", "Unable to delete recording", e);
            }

            audioUri = null;
        }
    }
}
