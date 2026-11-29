package com.safesasti.app.data;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.safesasti.app.config.BackendConfig;
import com.safesasti.app.model.OtpRequestResult;
import com.safesasti.app.model.OtpVerificationResult;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Manages communication between the Android application and
 * the Google Apps Script authentication backend.
 *
 * Responsible for requesting, resending, and verifying OTP codes,
 * preparing JSON request bodies, processing server responses,
 * and handling network communication errors.
 *
 * Uses asynchronous HTTP requests to avoid blocking the main UI thread.
 */
public class OtpApiRepository {

    // Content type used for JSON API requests.
    private static final MediaType JSON =
            MediaType.get("application/json; charset=utf-8");

    // Shared HTTP client reused across OTP operations.
    private static final OkHttpClient client =
            new OkHttpClient.Builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(45, TimeUnit.SECONDS)
                    .writeTimeout(15, TimeUnit.SECONDS)
                    .callTimeout(60, TimeUnit.SECONDS)

                    // Avoid automatic connection retries that could
                    // repeat OTP-related operations.
                    .retryOnConnectionFailure(false)

                    // Allow Google Apps Script response redirects.
                    .followRedirects(true)
                    .build();

    // Dispatches asynchronous network callbacks to the main UI thread.
    private final Handler mainHandler =
            new Handler(Looper.getMainLooper());

    /**
     * Generic callback interface for returning processed API results
     * or communication errors to the calling component.
     *
     * @param <T> Expected API result model.
     */
    public interface ApiCallback<T> {

        /**
         * Called when a server response has been successfully processed.
         *
         * The returned result may still represent a rejected
         * authentication or verification operation.
         *
         * @param result Processed API response.
         */
        void onSuccess(T result);

        /**
         * Called when request preparation, network communication,
         * or response processing fails.
         *
         * @param message Description of the encountered error.
         */
        void onFailure(String message);
    }

    /**
     * Internal callback interface used by the shared HTTP request handler.
     *
     * Separates raw JSON response processing from the public
     * OTP-specific result models.
     */
    private interface JsonCallback {

        /**
         * Called when a valid JSON response has been received.
         *
         * @param json Parsed server response.
         */
        void onResponse(JSONObject json);

        /**
         * Called when HTTP communication or JSON processing fails.
         *
         * @param message Description of the encountered error.
         */
        void onFailure(String message);
    }

    /**
     * Requests or resends an OTP for the provided school
     * identification number and institutional role.
     *
     * Sends the request to the authentication backend, which
     * validates the school record and manages OTP generation,
     * delivery, expiration, and resend restrictions.
     *
     * Converts the server response into an OtpRequestResult.
     *
     * @param identificationNumber Official STI identification number.
     * @param role Selected institutional role.
     * @param callback Callback receiving the processed request result.
     */
    public void requestOtp(
            String identificationNumber,
            String role,
            ApiCallback<OtpRequestResult> callback
    ) {

        try {

            // Prepare the JSON payload required by the OTP request endpoint.
            JSONObject body = new JSONObject();

            body.put("action", "requestOtp");
            body.put("identificationNumber", identificationNumber);
            body.put("role", role);

            sendRequest(body, new JsonCallback() {

                @Override
                public void onResponse(JSONObject json) {

                    // Convert the backend response into a structured
                    // result containing OTP request information.
                    OtpRequestResult result =
                            new OtpRequestResult(
                                    json.optBoolean("success"),
                                    json.optString("code"),
                                    json.optString("message"),
                                    json.optString("requestId"),
                                    json.optString("maskedEmail"),
                                    json.optInt("expiresIn"),
                                    json.optInt("resendAfter")
                            );

                    callback.onSuccess(result);
                }

                @Override
                public void onFailure(String message) {

                    // Forward communication errors to the caller.
                    callback.onFailure(message);
                }
            });

        } catch (JSONException e) {

            // Handle errors encountered while preparing the request.
            callback.onFailure(
                    "Unable to prepare verification request."
            );
        }
    }

    /**
     * Submits an entered OTP to the authentication backend
     * for verification.
     *
     * Associates the submitted OTP with its identification number
     * and request identifier.
     *
     * Converts the server response into an OtpVerificationResult,
     * which may contain a Firebase custom authentication token
     * following successful verification.
     *
     * This method does not directly authenticate the Firebase user.
     *
     * @param identificationNumber Official STI identification number.
     * @param requestId Identifier of the current OTP request.
     * @param otp One-time password entered by the user.
     * @param callback Callback receiving the processed verification result.
     */
    public void verifyOtp(
            String identificationNumber,
            String requestId,
            String otp,
            ApiCallback<OtpVerificationResult> callback
    ) {

        try {

            // Prepare the JSON payload required by the OTP verification endpoint.
            JSONObject body = new JSONObject();

            body.put("action", "verifyOtp");
            body.put("identificationNumber", identificationNumber);
            body.put("requestId", requestId);
            body.put("otp", otp);

            sendRequest(body, new JsonCallback() {

                @Override
                public void onResponse(JSONObject json) {

                    // Convert the backend response into a structured
                    // verification and authentication result.
                    OtpVerificationResult result =
                            new OtpVerificationResult(
                                    json.optBoolean("success"),
                                    json.optString("code"),
                                    json.optString("message"),
                                    json.optString("uid"),
                                    json.optBoolean("isNewUser"),
                                    json.optString("customToken"),
                                    json.optInt("remainingAttempts", -1)
                            );

                    callback.onSuccess(result);
                }

                @Override
                public void onFailure(String message) {

                    // Forward communication errors to the caller.
                    callback.onFailure(message);
                }
            });

        } catch (JSONException e) {

            // Handle errors encountered while preparing the request.
            callback.onFailure(
                    "Unable to prepare OTP verification."
            );
        }
    }

    /**
     * Executes an asynchronous HTTP POST request to the
     * configured authentication backend.
     *
     * Converts the supplied JSON object into an HTTP request body,
     * validates the HTTP response, parses the returned JSON,
     * and dispatches callbacks to the main UI thread.
     *
     * Shared by OTP request and verification operations to avoid
     * duplicating network communication logic.
     *
     * @param json JSON payload to send to the backend.
     * @param callback Internal callback receiving the parsed response
     *                 or an error message.
     */
    private void sendRequest(
            JSONObject json,
            JsonCallback callback
    ) {

        // Serialize the JSON payload into an HTTP request body.
        RequestBody requestBody =
                RequestBody.create(json.toString(), JSON);

        // Configure the POST request using the centralized API endpoint.
        Request request = new Request.Builder()
                .url(BackendConfig.API_URL)
                .post(requestBody)
                .build();

        // Execute the request asynchronously without blocking the UI.
        client.newCall(request).enqueue(new Callback() {

            /**
             * Handles network communication failures, including
             * connection problems and request timeouts.
             *
             * @param call Associated HTTP request.
             * @param e Exception describing the communication failure.
             */
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {

                // Return the error on the main UI thread.
                mainHandler.post(() ->
                        callback.onFailure(
                                "Unable to connect to the server. "
                                        + "Please check your internet connection "
                                        + "and try again."
                        )
                );
            }

            /**
             * Processes the HTTP response returned by the backend.
             *
             * Validates the HTTP status and response body before
             * parsing the JSON response.
             *
             * @param call Associated HTTP request.
             * @param response HTTP response received from the backend.
             */
            @Override
            public void onResponse(
                    @NonNull Call call,
                    @NonNull Response response
            ) {

                // Automatically close the response and its associated
                // resources after processing.
                try (Response result = response) {

                    // Reject unsuccessful HTTP responses or missing bodies.
                    if (!result.isSuccessful()
                            || result.body() == null) {

                        mainHandler.post(() ->
                                callback.onFailure(
                                        "Server is temporarily unavailable."
                                )
                        );

                        return;
                    }

                    // Read the response body and parse its JSON content.
                    String responseBody =
                            result.body().string();

                    JSONObject responseJson =
                            new JSONObject(responseBody);

                    // Deliver the parsed response on the main UI thread.
                    mainHandler.post(() ->
                            callback.onResponse(responseJson)
                    );

                } catch (IOException | JSONException e) {

                    // Handle unreadable or malformed server responses.
                    mainHandler.post(() ->
                            callback.onFailure(
                                    "Unable to process server response."
                            )
                    );
                }
            }
        });
    }
}
