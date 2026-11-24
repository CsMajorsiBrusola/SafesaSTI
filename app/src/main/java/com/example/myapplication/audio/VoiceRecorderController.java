package com.example.myapplication.audio;

import android.annotation.SuppressLint;
import android.widget.ImageButton;
import android.widget.TextView;
import com.example.myapplication.R;

public class VoiceRecorderController {

    private final ImageButton btnRecord;
    private final TextView tvRecordStatus;

    private boolean isRecording = false;
    private boolean hasRecorded = false;

    public VoiceRecorderController(ImageButton btnRecord, TextView tvRecordStatus) {
        this.btnRecord = btnRecord;
        this.tvRecordStatus = tvRecordStatus;
    }

    public void attach() {
        btnRecord.setOnClickListener(v -> toggleRecording());
    }

    @SuppressLint("SetTextI18n")
    private void toggleRecording() {
        if (isRecording) {
            isRecording = false;
            hasRecorded = true;
            btnRecord.setBackgroundResource(R.drawable.bg_circle_gray);
            tvRecordStatus.setText("Voice Message Recorded");
        } else {
            isRecording = true;
            btnRecord.setBackgroundResource(R.drawable.bg_circle_red);
            tvRecordStatus.setText("Recording Voice Message...");
        }
    }

    @SuppressLint("SetTextI18n")
    public void reset() {
        isRecording = false;
        hasRecorded = false;
        btnRecord.setBackgroundResource(R.drawable.bg_circle_gray);
        tvRecordStatus.setText("Tap the button to record a voice message");
    }

    public boolean hasRecordedAudio() {
        return hasRecorded;
    }
}