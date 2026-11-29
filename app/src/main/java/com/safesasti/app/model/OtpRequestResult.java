package com.safesasti.app.model;

/**
 * Represents the result of an OTP request or resend operation
 * returned by the authentication backend.
 *
 * Contains the operation status, response information, OTP request
 * identifier, masked recipient email, expiration duration,
 * and resend cooldown duration.
 *
 * Used by OtpApiRepository to provide structured response data
 * to the onboarding and OTP verification interfaces.
 */
public class OtpRequestResult {

    // Indicates whether the OTP request was successful.
    public final boolean success;

    // Backend response code identifying the operation result.
    public final String code;

    // Descriptive message returned by the backend.
    public final String message;

    // Unique identifier associated with the OTP request.
    public final String requestId;

    // Partially concealed email address of the OTP recipient.
    public final String maskedEmail;

    // Remaining OTP validity duration in seconds.
    public final int expiresIn;

    // Required waiting duration before requesting another OTP, in seconds.
    public final int resendAfter;

    /**
     * Initializes an OTP request result using the response
     * received from the authentication backend.
     *
     * @param success Indicates whether the OTP request succeeded.
     * @param code Backend response code.
     * @param message Descriptive response message.
     * @param requestId Identifier of the generated OTP request.
     * @param maskedEmail Partially concealed recipient email address.
     * @param expiresIn OTP validity duration in seconds.
     * @param resendAfter OTP resend cooldown duration in seconds.
     */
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
