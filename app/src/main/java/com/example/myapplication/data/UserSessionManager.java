package com.example.myapplication.data;

import android.content.Context;
import android.content.SharedPreferences;

public class UserSessionManager {

    private static final String PREF_NAME = "SafesaSTISession";
    private static final String KEY_USER_ID = "special_id_number";
    private static final String KEY_USER_ROLE = "user_role";

    private final SharedPreferences prefs;

    public UserSessionManager(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public void saveUserSession(String specialId, String role) {
        prefs.edit()
                .putString(KEY_USER_ID, specialId.trim())
                .putString(KEY_USER_ROLE, role)
                .apply();
    }

    public boolean isUserRegistered() {
        String id = getUserId();
        return id != null && !id.isEmpty();
    }

    public String getUserId() {
        return prefs.getString(KEY_USER_ID, null);
    }

    public String getUserRole() {
        return prefs.getString(KEY_USER_ROLE, "Student");
    }

    public void clearSession() {
        prefs.edit().clear().apply();
    }
}