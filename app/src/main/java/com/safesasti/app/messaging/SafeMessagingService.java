package com.safesasti.app.messaging;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import com.safesasti.app.R;

/**
 * Handles incoming Firebase Cloud Messaging notifications
 * and Firebase Installation ID registration updates.
 *
 * Displays notifications manually when the application
 * receives an FCM message while in the foreground.
 */
public class SafeMessagingService extends FirebaseMessagingService {

    private static final String TAG = "SafeFCM";

    private static final String CHANNEL_ID = "emergency_updates";
    private static final String CHANNEL_NAME = "Emergency Updates";

    /**
     * Called when the application successfully registers
     * with Firebase Cloud Messaging.
     */
    @Override
    public void onRegistered(@NonNull String installationId) {
        super.onRegistered(installationId);

        Log.d(TAG, "FCM registration successful");
    }

    /**
     * Handles incoming messages delivered by Firebase.
     */
    @Override
    public void onMessageReceived(@NonNull RemoteMessage message) {
        super.onMessageReceived(message);

        Log.d(TAG, "FCM message received");

        RemoteMessage.Notification notification =
                message.getNotification();

        if (notification == null) {
            return;
        }

        String title = notification.getTitle();
        String body = notification.getBody();

        // Provide fallback notification content.
        if (title == null || title.trim().isEmpty()) {
            title = "SAFEsaSTI";
        }

        if (body == null || body.trim().isEmpty()) {
            body = "You have received a new emergency update.";
        }

        showNotification(title, body);
    }

    /**
     * Creates the emergency notification channel for Android 8.0
     * (API 26) and later.
     *
     * The channel supports high-priority emergency notifications,
     * vibration, and privacy-conscious lock-screen presentation.
     *
     * Actual notification visibility remains subject to the user's
     * device settings and notification channel preferences.
     */
    private void createNotificationChannel() {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            NotificationChannel channel =
                    new NotificationChannel(
                            CHANNEL_ID,
                            CHANNEL_NAME,
                            NotificationManager.IMPORTANCE_HIGH
                    );

            channel.setDescription(
                    "Emergency report acknowledgments, dispatcher "
                            + "updates, and campus safety advisories."
            );

            // Enable vibration for incoming emergency notifications.
            channel.enableVibration(true);

            // Protect sensitive notification content on the lock screen.
            channel.setLockscreenVisibility(
                    Notification.VISIBILITY_PRIVATE
            );

            NotificationManager manager =
                    getSystemService(NotificationManager.class);

            // Register the notification channel with Android.
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    /**
     * Displays an incoming notification while the
     * application is running in the foreground.
     *
     * @param title Notification title.
     * @param body Notification message.
     */
    private void showNotification(String title, String body) {

        // Android 13+ requires notification permission.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
        ) != PackageManager.PERMISSION_GRANTED) {

            Log.w(TAG, "Notification permission not granted");
            return;
        }

        createNotificationChannel();

        // Generate a unique notification identifier.
        int notificationId =
                (int) (System.currentTimeMillis() & 0x7FFFFFFF);

        // Open the application when the notification is tapped.
        Intent intent = getPackageManager()
                .getLaunchIntentForPackage(getPackageName());

        NotificationCompat.Builder builder =
                new NotificationCompat.Builder(this, CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_safesasti_notification)
                        .setContentTitle(title)
                        .setContentText(body)
                        .setStyle(
                                new NotificationCompat.BigTextStyle()
                                        .bigText(body)
                        )
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setCategory(NotificationCompat.CATEGORY_MESSAGE)

                        // Protect sensitive emergency information
                        // when notifications appear on the lock screen.
                        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)

                        .setDefaults(NotificationCompat.DEFAULT_ALL)
                        .setAutoCancel(true);

        if (intent != null) {

            intent.addFlags(
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_SINGLE_TOP
            );

            PendingIntent pendingIntent =
                    PendingIntent.getActivity(
                            this,
                            notificationId,
                            intent,
                            PendingIntent.FLAG_UPDATE_CURRENT
                                    | PendingIntent.FLAG_IMMUTABLE
                    );

            builder.setContentIntent(pendingIntent);
        }

        NotificationManagerCompat manager =
                NotificationManagerCompat.from(this);

        if (!manager.areNotificationsEnabled()) {
            Log.w(TAG, "Application notifications are disabled");
            return;
        }

        try {
            manager.notify(notificationId, builder.build());

            Log.d(TAG, "Foreground notification displayed");

        } catch (SecurityException exception) {

            Log.e(TAG, "Unable to display notification", exception);
        }
    }
}