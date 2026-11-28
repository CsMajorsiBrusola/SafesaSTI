package com.safesasti.app.model;

public class OtpRequestResult {

    public final boolean success;
    public final String code;
    public final String message;
    public final String requestId;
    public final String maskedEmail;
    public final int expiresIn;
    public final int resendAfter;

    public OtpRequestResult(
            boolean success,
            String code,
            String message,
            String requestId,
            String maskedEmail,
            int expiresIn,
            int resendAfter
    ) {
        this.success = success;
        this.code = code;
        this.message = message;
        this.requestId = requestId;
        this.maskedEmail = maskedEmail;
        this.expiresIn = expiresIn;
        this.resendAfter = resendAfter;
    }
}