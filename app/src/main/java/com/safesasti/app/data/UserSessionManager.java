package com.safesasti.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.firebase.auth.FirebaseAuth;
import com.safesasti.app.messaging.NotificationTopicManager;

/**
 * Manages persistent user session information within the application.
 *
 * Uses SharedPreferences to store the user's school identification
 * number, institutional role, and Firebase UID.
 *
 * Integrates with Firebase Authentication to ensure that locally
 * stored session information belongs to the currently authenticated user.
 *
 * Allows users to retain their session across application restarts
 * without repeating the onboarding and OTP verification process.
 */
public class UserSessionManager {

    // SharedPreferences file used for local session storage.
    private static final String PREF_NAME = "SafesaSTISession";

    // Keys used to store and retrieve session information.
    private static final String KEY_USER_ID = "special_id_number";
    private static final String KEY_USER_ROLE = "user_role";
    private static final String KEY_FIREBASE_UID = "firebase_uid";

    // Local session storage and Firebase authentication instance.
    private final SharedPreferences prefs;
    private final FirebaseAuth firebaseAuth;

    /**
     * Initializes the session manager and its required
     * local storage and authentication components.
     *
     * Uses the application context to avoid retaining
     * unnecessary references to individual activities.
     *
     * @param context Context used to access SharedPreferences.
     */
    public UserSessionManager(Context context) {

        // Initialize private application-level session storage.
        prefs = context.getApplicationContext()
                .getSharedPreferences(
                        PREF_NAME,
                        Context.MODE_PRIVATE
                );

        firebaseAuth = FirebaseAuth.getInstance();
    }

    /**
     * Saves the authenticated user's session information
     * in local application storage.
     *
     * Requires an authenticated Firebase user before storing
     * the school identification number, institutional role,
     * and corresponding Firebase UID.
     *
     * @param specialId Official STI identification number.
     * @param role Institutional role of the authenticated user.
     * @throws IllegalStateException If no Firebase user is authenticated.
     */
    public void saveUserSession(String specialId, String role) {

        String uid = getFirebaseUid();

        // Prevent session creation without Firebase authentication.
        if (uid == null) {

            throw new IllegalStateException(
                    "User must be authenticated before saving a session."
            );
        }

        // Associate locally stored identity information with
        // the currently authenticated Firebase UID.
        prefs.edit()
                .putString(KEY_USER_ID, specialId.trim())
                .putString(KEY_USER_ROLE, role)
                .putString(KEY_FIREBASE_UID, uid)
                .apply();
    }

    /**
     * Determines whether a matching local user session exists.
     *
     * Checks that a Firebase user is authenticated, the current UID
     * matches the locally stored UID, and a school identification
     * number is available.
     *
     * This method does not independently verify the user's
     * account status or school directory record on the server.
     *
     * @return True if the local session matches the authenticated user.
     */
    public boolean isUserRegistered() {

        String uid = getFirebaseUid();

        // Ensure stored session information belongs to
        // the currently authenticated Firebase user.
        return uid != null
                && uid.equals(prefs.getString(KEY_FIREBASE_UID, null))
                && prefs.getString(KEY_USER_ID, null) != null;
    }

    /**
     * Retrieves the institutional role associated with
     * the currently authenticated user's local session.
     *
     * @return The stored institutional role, or null
     *         if no matching authenticated session exists.
     */
    public String getUserRole() {

        if (!isUserRegistered()) {
            return null;
        }

        return prefs.getString(KEY_USER_ROLE, null);
    }

    /**
     * Retrieves the Firebase UID of the currently
     * authenticated user.
     *
     * @return Firebase UID or null if no user is authenticated.
     */
    public String getFirebaseUid() {

        if (firebaseAuth.getCurrentUser() == null) {
            return null;
        }

        return firebaseAuth.getCurrentUser().getUid();
    }

    /**
     * Clears the current user session and requests removal
     * of institutional notification topic subscriptions.
     */
    public void clearSession() {

        // Request removal of institutional topic subscriptions.
        NotificationTopicManager.unsubscribeAll();

        // End the current Firebase authentication session.
        firebaseAuth.signOut();

        // Remove locally stored session information.
        prefs.edit().clear().apply();
    }
}
