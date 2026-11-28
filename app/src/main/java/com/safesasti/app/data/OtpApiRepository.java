package com.safesasti.app.data;

import android.os.Handler;
import android.os.Looper;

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

public class OtpApiRepository {

    private static final MediaType JSON =
            MediaType.get("application/json; charset=utf-8");

    private static final OkHttpClient client =
            new OkHttpClient.Builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(45, TimeUnit.SECONDS)
                    .writeTimeout(15, TimeUnit.SECONDS)
                    .callTimeout(60, TimeUnit.SECONDS)
                    .retryOnConnectionFailure(false)
                    .followRedirects(true)
                    .build();

    private final Handler mainHandler =
            new Handler(Looper.getMainLooper());

    public interface ApiCallback<T> {

        void onSuccess(T result);

        void onFailure(String message);
    }

    private interface JsonCallback {

        void onResponse(JSONObject json);

        void onFailure(String message);
    }

    // Request or resend OTP
    public void requestOtp(
            String identificationNumber,
            String role,
            ApiCallback<OtpRequestResult> callback
    ) {

        try {

            JSONObject body = new JSONObject();

            body.put("action", "requestOtp");
            body.put("identificationNumber", identificationNumber);
            body.put("role", role);

            sendRequest(body, new JsonCallback() {

                @Override
                public void onResponse(JSONObject json) {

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
                    callback.onFailure(message);
                }
            });

        } catch (JSONException e) {

            callback.onFailure(
                    "Unable to prepare verification request."
            );
        }
    }

    // Verify submitted OTP
    public void verifyOtp(
            String identificationNumber,
            String requestId,
            String otp,
            ApiCallback<OtpVerificationResult> callback
    ) {

        try {

            JSONObject body = new JSONObject();

            body.put("action", "verifyOtp");
            body.put("identificationNumber", identificationNumber);
            body.put("requestId", requestId);
            body.put("otp", otp);

            sendRequest(body, new JsonCallback() {

                @Override
                public void onResponse(JSONObject json) {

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
                    callback.onFailure(message);
                }
            });

        } catch (JSONException e) {

            callback.onFailure(
                    "Unable to prepare OTP verification."
            );
        }
    }

    // Shared HTTP request handler
    private void sendRequest(
            JSONObject json,
            JsonCallback callback
    ) {

        RequestBody requestBody =
                RequestBody.create(json.toString(), JSON);

        Request request = new Request.Builder()
                .url(BackendConfig.API_URL)
                .post(requestBody)
                .build();

        client.newCall(request).enqueue(new Callback() {

            @Override
            public void onFailure(Call call, IOException e) {

                mainHandler.post(() ->
                        callback.onFailure(
                                "Unable to connect to the server. "
                                        + "Please check your internet connection "
                                        + "and try again."
                        )
                );
            }

            @Override
            public void onResponse(
                    Call call,
                    Response response
            ) {

                try (Response result = response) {

                    if (!result.isSuccessful()
                            || result.body() == null) {

                        mainHandler.post(() ->
                                callback.onFailure(
                                        "Server is temporarily unavailable."
                                )
                        );

                        return;
                    }

                    String responseBody =
                            result.body().string();

                    JSONObject responseJson =
                            new JSONObject(responseBody);

                    mainHandler.post(() ->
                            callback.onResponse(responseJson)
                    );

                } catch (IOException | JSONException e) {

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