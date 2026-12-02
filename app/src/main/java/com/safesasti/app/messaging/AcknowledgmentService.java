package com.safesasti.app.messaging;

import android.util.Log;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Requests automatic acknowledgment of successfully
 * submitted emergency reports.
 *
 * Notification processing, report ownership validation,
 * duplicate prevention, and retry management are handled
 * by the SAFEsaSTI backend.
 *
 * Failed requests do not affect emergency report submission.
 */
public final class AcknowledgmentService {

    private static final String TAG = "SafeAcknowledgment";

    private static final String FCM_ENDPOINT =
            "https://script.google.com/macros/s/AKfycbwxfdm8YNmj8cIgXDKhVxc4MVryP3h33eF0ay9T9A9rT0a2Uh8-VR5hNcUWdYX4th3IWQ/exec";

    private static final int CONNECTION_TIMEOUT = 15000;
    private static final int READ_TIMEOUT = 30000;

    // Execute network requests outside the main UI thread.
    private static final ExecutorService executor =
            Executors.newSingleThreadExecutor();

    /**
     * Prevents unnecessary instantiation of this utility class.
     */
    private AcknowledgmentService() {
    }

    /**
     * Requests acknowledgment for a committed emergency report.
     *
     * @param reportId Unique Firestore report document ID.
     */
    public static void requestAcknowledgment(String reportId) {

        // Validate the report identifier.
        if (reportId == null
                || !reportId.matches("[A-Za-z0-9_-]{1,128}")) {

            Log.w(TAG, "Invalid report ID");
            return;
        }

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null) {

            Log.w(TAG, "No authenticated reporter");
            return;
        }

        // Retrieve a valid Firebase Authentication ID token.
        user.getIdToken(false)
                .addOnSuccessListener(result -> {

                    String idToken = result.getToken();

                    if (idToken == null || idToken.isEmpty()) {

                        Log.w(TAG, "Authentication token unavailable");
                        return;
                    }

                    // Ensure the authentication session has not changed.
                    FirebaseUser currentUser =
                            FirebaseAuth.getInstance().getCurrentUser();

                    if (currentUser == null
                            || !user.getUid().equals(currentUser.getUid())) {

                        Log.w(TAG, "Authentication session changed");
                        return;
                    }

                    executor.execute(() ->
                            sendRequest(reportId, idToken));

                })
                .addOnFailureListener(error -> Log.w(TAG,
                        "Unable to retrieve authentication token",
                        error));
    }

    /**
     * Sends an authenticated acknowledgment request
     * to the Google Apps Script backend.
     *
     * @param reportId Committed emergency report ID.
     * @param idToken Firebase Authentication ID token.
     */
    private static void sendRequest(
            String reportId,
            String idToken) {

        HttpURLConnection connection = null;

        try {

            // Construct the authenticated request payload.
            JSONObject payload = new JSONObject();

            payload.put("action", "acknowledge");
            payload.put("reportId", reportId);
            payload.put("idToken", idToken);

            byte[] requestBody = payload.toString()
                    .getBytes(StandardCharsets.UTF_8);

            URL url = new URL(FCM_ENDPOINT);

            connection = (HttpURLConnection)
                    url.openConnection();

            connection.setRequestMethod("POST");
            connection.setConnectTimeout(CONNECTION_TIMEOUT);
            connection.setReadTimeout(READ_TIMEOUT);
            connection.setDoOutput(true);
            connection.setInstanceFollowRedirects(true);

            connection.setRequestProperty(
                    "Content-Type",
                    "text/plain;charset=UTF-8"
            );

            connection.setRequestProperty(
                    "Accept",
                    "application/json"
            );

            // Submit the request to Apps Script.
            try (OutputStream output =
                         connection.getOutputStream()) {

                output.write(requestBody);
                output.flush();
            }

            int responseCode = connection.getResponseCode();

            if (responseCode < 200 || responseCode >= 300) {

                Log.w(TAG,
                        "Acknowledgment HTTP error: "
                                + responseCode);

                return;
            }

            // Read the backend's JSON response.
            StringBuilder response = new StringBuilder();

            try (BufferedReader reader =
                         new BufferedReader(
                                 new InputStreamReader(
                                         connection.getInputStream(),
                                         StandardCharsets.UTF_8
                                 )
                         )) {

                String line;

                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
            }

            JSONObject result =
                    new JSONObject(response.toString());

            // Validate the backend response.
            if (!result.optBoolean("success", false)) {

                Log.w(TAG,
                        "Acknowledgment request rejected");

                return;
            }

            String status =
                    result.optString("status", "unknown");

            Log.i(TAG,
                    "Acknowledgment status: " + status);

        } catch (Exception error) {

            // The scheduled backend trigger will recover
            // eligible reports if this request fails.
            Log.w(TAG,
                    "Acknowledgment request failed",
                    error);

        } finally {

            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}