package com.safesasti.app.model;

/**
 * Represents the result of an OTP verification operation
 * returned by the authentication backend.
 *
 * Contains the verification status, response information,
 * Firebase UID, account creation status, custom authentication
 * token, and remaining verification attempts.
 *
 * Used by OtpApiRepository to provide structured verification
 * results to the calling activity.
 */
public class OtpVerificationResult {

    // Indicates whether OTP verification was successful.
    public final boolean success;

    // Backend response code identifying the verification result.
    public final String code;

    // Descriptive message returned by the backend.
    public final String message;

    // Firebase UID associated with the verified user.
    public final String uid;

    // Indicates whether the backend identified the user as newly registered.
    public final boolean isNewUser;

    // Firebase custom authentication token issued after successful verification.
    // This is sensitive authentication data and must not be logged.
    public final String customToken;

    // Number of remaining OTP verification attempts.
    // A value of -1 indicates that the attempt count is unavailable.
    public final int remainingAttempts;

    /**
     * Initializes an OTP verification result using the response
     * received from the authentication backend.
     *
     * @param success Indicates whether OTP verification succeeded.
     * @param code Backend response code.
     * @param message Descriptive response message.
     * @param uid Firebase UID associated with the verified user.
     * @param isNewUser Indicates whether the user is newly registered.
     * @param customToken Custom token used for Firebase authentication.
     * @param remainingAttempts Number of remaining verification attempts,
     *                          or -1 if unavailable.
     */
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
