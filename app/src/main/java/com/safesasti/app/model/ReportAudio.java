package com.safesasti.app.model;

import com.google.firebase.firestore.Blob;
import com.google.firebase.firestore.FieldValue;

import java.util.HashMap;
import java.util.Map;

/**
 * Represents the audio recording associated with an emergency report.
 *
 * Responsible for validating audio data, converting raw audio bytes
 * into a Firestore-compatible Blob, and preparing audio metadata
 * for database submission.
 *
 * Stores the original audio encoding without performing
 * compression or format conversion.
 */
public class ReportAudio {

    // Maximum permitted audio size of 256 KiB (262,144 bytes).
    public static final int MAX_AUDIO_SIZE_BYTES = 256 * 1024;

    // Firebase UID of the authenticated reporter.
    private final String reporterUid;

    // Binary representation of the recorded audio.
    private final Blob audioData;

    // Original audio file size in bytes.
    private final int sizeBytes;

    /**
     * Initializes an audio document using the authenticated
     * reporter's UID and recorded audio bytes.
     *
     * Validates the reporter UID, ensures audio data is present,
     * and enforces the maximum permitted audio size before
     * converting the byte array into a Firestore Blob.
     *
     * @param reporterUid Firebase UID of the authenticated reporter.
     * @param audioBytes Raw bytes of the completed audio recording.
     * @throws IllegalArgumentException If the reporter UID is invalid,
     *         audio data is empty, or the maximum size is exceeded.
     */
    public ReportAudio(
            String reporterUid,
            byte[] audioBytes) {

        // Ensure the recording is associated with a valid UID string.
        if (reporterUid == null || reporterUid.trim().isEmpty()) {

            throw new IllegalArgumentException(
                    "Invalid reporter UID."
            );
        }

        // Reject missing or empty audio recordings.
        if (audioBytes == null || audioBytes.length == 0) {

            throw new IllegalArgumentException(
                    "Audio recording is empty."
            );
        }

        // Enforce the audio size limit before creating the Blob.
        if (audioBytes.length > MAX_AUDIO_SIZE_BYTES) {

            throw new IllegalArgumentException(
                    "Audio recording exceeds the maximum file size."
            );
        }

        this.reporterUid = reporterUid;

        // Convert the original audio bytes into Firestore's binary type.
        // This preserves the existing MPEG-4/AAC audio encoding.
        this.audioData = Blob.fromBytes(audioBytes);

        // Retain the original byte count for validation and retrieval.
        this.sizeBytes = audioBytes.length;
    }

    /**
     * Converts the audio recording and its metadata into
     * a Firestore-compatible key-value map.
     *
     * Includes the reporter UID, binary audio data, MIME type,
     * original file size, and server-generated timestamp.
     *
     * The resulting map is submitted alongside its corresponding
     * emergency report through an atomic batch operation.
     *
     * @return Map containing the audio document fields.
     */
    public Map<String, Object> toMap() {

        Map<String, Object> audio = new HashMap<>();

        // Associate the recording with its reporter.
        audio.put("reporterUid", reporterUid);

        // Store the recording as binary data.
        audio.put("audioData", audioData);

        // Identify the expected MPEG-4 audio container format.
        audio.put("mimeType", "audio/mp4");

        // Store the original audio size for integrity validation.
        audio.put("sizeBytes", sizeBytes);

        // Use the Firestore server timestamp instead of the device clock.
        audio.put("createdAt", FieldValue.serverTimestamp());

        return audio;
    }
}
