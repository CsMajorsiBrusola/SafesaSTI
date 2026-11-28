package com.safesasti.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.firebase.auth.FirebaseAuth;

public class UserSessionManager {

    private static final String PREF_NAME = "SafesaSTISession";
    private static final String KEY_USER_ID = "special_id_number";
    private static final String KEY_USER_ROLE = "user_role";
    private static final String KEY_FIREBASE_UID = "firebase_uid";

    private final SharedPreferences prefs;
    private final FirebaseAuth firebaseAuth;

    public UserSessionManager(Context context) {

        prefs = context.getApplicationContext()
                .getSharedPreferences(
                        PREF_NAME,
                        Context.MODE_PRIVATE
                );

        firebaseAuth = FirebaseAuth.getInstance();
    }

    public void saveUserSession(String specialId, String role) {

        String uid = getFirebaseUid();

        if (uid == null) {
            throw new IllegalStateException(
                    "User must be authenticated before saving a session."
            );
        }

        prefs.edit()
                .putString(KEY_USER_ID, specialId.trim())
                .putString(KEY_USER_ROLE, role)
                .putString(KEY_FIREBASE_UID, uid)
                .apply();
    }

    public boolean isUserRegistered() {

        String uid = getFirebaseUid();

        return uid != null
                && uid.equals(prefs.getString(KEY_FIREBASE_UID, null))
                && prefs.getString(KEY_USER_ID, null) != null;
    }

    public String getUserId() {

        if (!isUserRegistered()) return null;

        return prefs.getString(KEY_USER_ID, null);
    }

    public String getUserRole() {

        if (!isUserRegistered()) return null;

        return prefs.getString(KEY_USER_ROLE, null);
    }

    public String getFirebaseUid() {

        if (firebaseAuth.getCurrentUser() == null) {
            return null;
        }

        return firebaseAuth.getCurrentUser().getUid();
    }

    public void clearSession() {

        firebaseAuth.signOut();

        prefs.edit().clear().apply();
    }
}