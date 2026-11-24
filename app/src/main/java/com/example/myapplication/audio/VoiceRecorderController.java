package com.example.myapplication.audio;

import android.os.CountDownTimer;
import android.widget.ImageButton;
import android.widget.TextView;
import com.example.myapplication.R;

public class VoiceRecorderController {

    public interface RecordingListener {
        void onRecordingFinished();
    }

    private final ImageButton btnRecord;
    private final TextView tvRecordStatus;
    private final long maxDurationMillis;
    private final RecordingListener listener;

    private CountDownTimer countDownTimer;
    private boolean isRecording = false;
    private boolean hasRecorded = false;

    public VoiceRecorderController(ImageButton btnRecord, TextView tvRecordStatus, long maxDurationMillis, RecordingListener listener) {
        this.btnRecord = btnRecord;
        this.tvRecordStatus = tvRecordStatus;
        this.maxDurationMillis = maxDurationMillis;
        this.listener = listener;
    }

    public void attach() {
        btnRecord.setOnClickListener(v -> {
            if (!isRecording) {
                startTimedRecording();
            }
        });
    }

    private void startTimedRecording() {
        isRecording = true;
        hasRecorded = false;
        btnRecord.setEnabled(false); // Prevent accidental double-tap cancellation
        btnRecord.setBackgroundResource(R.drawable.bg_circle_red);

        cancelTimer();
        countDownTimer = new CountDownTimer(maxDurationMillis, 1000) {
            @Override
            public void onTick(long millisUntilFinished) {
                long secondsLeft = (millisUntilFinished + 999) / 1000;
                tvRecordStatus.setText("Recording voice message... " + secondsLeft + "s");
            }

            @Override
            public void onFinish() {
                isRecording = false;
                hasRecorded = true;
                btnRecord.setEnabled(true);
                btnRecord.setBackgroundResource(R.drawable.bg_circle_gray);
                tvRecordStatus.setText("Voice Message Recorded ✓");

                if (listener != null) {
                    listener.onRecordingFinished();
                }
            }
        }.start();
    }

    public void reset() {
        cancelTimer();
        isRecording = false;
        hasRecorded = false;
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
}