package com.safesasti.app.messaging;

import android.util.Log;

import com.google.firebase.messaging.FirebaseMessaging;

import java.util.Locale;

/**
 * Manages Firebase Cloud Messaging topic subscriptions
 * based on the verified user's institutional role.
 */
public final class NotificationTopicManager {

    private static final String TAG = "NotificationTopics";

    private static final String TOPIC_STUDENTS = "students";
    private static final String TOPIC_FACULTY = "faculty";
    private static final String TOPIC_ALL_USERS = "all_users";

    private NotificationTopicManager() {
        // Prevent unnecessary class instantiation.
    }

    /**
     * Synchronizes topic subscriptions according
     * to the verified user's role.
     */
    public static void synchronizeTopics(String role) {

        if (role == null || role.trim().isEmpty()) {
            Log.e(TAG, "User role is missing.");
            return;
        }

        String normalizedRole =
                role.trim().toUpperCase(Locale.ROOT);

        switch (normalizedRole) {

            case "STUDENT":
                unsubscribe(TOPIC_FACULTY);
                subscribe(TOPIC_STUDENTS);
                subscribe(TOPIC_ALL_USERS);
                break;

            case "TEACHER":
            case "FACULTY":
                unsubscribe(TOPIC_STUDENTS);
                subscribe(TOPIC_FACULTY);
                subscribe(TOPIC_ALL_USERS);
                break;

            default:
                Log.e(TAG, "Unsupported user role.");
                unsubscribeAll();
                break;
        }
    }

    /**
     * Subscribes the current installation to a topic.
     */
    private static void subscribe(String topic) {

        FirebaseMessaging.getInstance()
                .subscribeToTopic(topic)
                .addOnCompleteListener(task -> {

                    if (task.isSuccessful()) {
                        Log.e(TAG, "Subscribed to: " + topic);
                    } else {
                        Log.e(TAG,
                                "Subscription failed: " + topic,
                                task.getException());
                    }
                });
    }

    /**
     * Removes the current installation from a topic.
     */
    private static void unsubscribe(String topic) {

        FirebaseMessaging.getInstance()
                .unsubscribeFromTopic(topic)
                .addOnCompleteListener(task -> {

                    if (task.isSuccessful()) {
                        Log.e(TAG, "Unsubscribed from: " + topic);
                    } else {
                        Log.e(TAG,
                                "Unsubscription failed: " + topic,
                                task.getException());
                    }
                });
    }

    /**
     * Removes all institutional topic subscriptions.
     * Call when the user logs out or resets their account.
     */
    public static void unsubscribeAll() {

        unsubscribe(TOPIC_STUDENTS);
        unsubscribe(TOPIC_FACULTY);
        unsubscribe(TOPIC_ALL_USERS);
    }
}

//LET ME IN