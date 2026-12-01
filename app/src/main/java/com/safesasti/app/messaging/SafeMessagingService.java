package com.safesasti.app.messaging;

import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

/**
 * Handles incoming Firebase Cloud Messaging notifications
 * and device registration token updates.
 */
public class SafeMessagingService extends FirebaseMessagingService {

    private static final String TAG = "SafeFCM";

    /**
     * Called when the application successfully registers
     * with Firebase Cloud Messaging.
     */
    @Override
    public void onRegistered(@NonNull String installationId) {
        super.onRegistered(installationId);

        Log.e(TAG, "FCM Installation ID: " + installationId);
    }

    /**
     * Handles incoming messages delivered by Firebase.
     */
    @Override
    public void onMessageReceived(@NonNull RemoteMessage message) {
        super.onMessageReceived(message);

        Log.d(TAG, "Message received");

        if (message.getNotification() != null) {
            Log.d(TAG, "Title: "
                    + message.getNotification().getTitle());

            Log.d(TAG, "Body: "
                    + message.getNotification().getBody());
        }
    }
}