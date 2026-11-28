package com.safesasti.app.model;

public class OtpVerificationResult {

    public final boolean success;
    public final String code;
    public final String message;
    public final String uid;
    public final boolean isNewUser;
    public final String customToken;
    public final int remainingAttempts;

    public OtpVerificationResult(
            boolean success,
            String code,
            String message,
            String uid,
            boolean isNewUser,
            String customToken,
            int remainingAttempts
    ) {
        this.success = success;
        this.code = code;
        this.message = message;
        this.uid = uid;
        this.isNewUser = isNewUser;
        this.customToken = customToken;
        this.remainingAttempts = remainingAttempts;
    }
}