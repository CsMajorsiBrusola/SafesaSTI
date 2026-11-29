
package com.safesasti.app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.safesasti.app.data.OtpApiRepository;
import com.safesasti.app.data.UserSessionManager;
import com.safesasti.app.model.OtpRequestResult;
import com.safesasti.app.model.OtpVerificationResult;
import com.safesasti.app.ui.OtpCountdownController;
import com.safesasti.app.ui.OtpInputController;
import com.safesasti.app.ui.VerificationDialogController;
import com.safesasti.app.ui.VerificationTimingController;

/**
 * Coordinates OTP verification and Firebase authentication.
 *
 * Responsible for managing verification requests, processing
 * backend responses, authenticating verified users, preserving
 * verification state, and navigating to the main activity.
 *
 * Delegates OTP input handling, countdown management, dialog
 * presentation, verification timing, backend communication,
 * and session management to their respective components.
 */
public class OtpActivity extends AppCompatActivity {

    // Intent extras received from OnboardingActivity.
    public static final String EXTRA_ID = "identificationNumber";
    public static final String EXTRA_ROLE = "role";
    public static final String EXTRA_MASKED_EMAIL = "maskedEmail";
    public static final String EXTRA_REQUEST_ID = "requestId";
    public static final String EXTRA_EXPIRES_IN = "expiresIn";
    public static final String EXTRA_RESEND_AFTER = "resendAfter";

    // Keys used to preserve verification state during recreation.
    private static final String KEY_RESEND_DEADLINE = "resendDeadline";
    private static final String KEY_EXPIRY_DEADLINE = "expiryDeadline";
    private static final String KEY_CODE_CONSUMED = "codeConsumed";

    // Default verification durations in seconds.
    private static final int DEFAULT_RESEND_AFTER = 60;
    private static final int DEFAULT_EXPIRES_IN = 300;

    // Controllers responsible for verification interface components.
    private OtpInputController otpInputController;
    private OtpCountdownController countdownController;
    private VerificationDialogController verificationDialogController;
    private VerificationTimingController verificationTimingController;

    // Backend communication and authentication dependencies.
    private OtpApiRepository otpApiRepository;
    private UserSessionManager sessionManager;
    private FirebaseAuth firebaseAuth;

    // Interface components managed directly by the activity.
    private Button btnVerifyOtp;
    private TextView btnResendOtp;
    private TextView tvMaskedEmail;

    // Information associated with the current verification request.
    private String identificationNumber;
    private String role;
    private String requestId;
    private String maskedEmail;

    // Prevents overlapping verification and resend operations.
    private boolean isBusy = false;

    // Indicates whether the current OTP can no longer be used.
    private boolean codeConsumed = false;

    /**
     * Initializes the OTP verification activity.
     *
     * Retrieves incoming verification details, initializes
     * dependencies and interface components, restores saved
     * verification state, and starts the resend countdown.
     *
     * @param savedInstanceState Previously saved activity state.
     */
    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_otp);

        // Prevent verification without the required request details.
        if (!readIntentExtras()) {

            finish();
            return;
        }

        initDependencies();
        initViews();
        restoreVerificationState(savedInstanceState);
        initListeners();

        updateMaskedEmail();

        // Synchronize the interface with the restored verification state.
        setBusy(false);

        countdownController.startResendCountdown();
    }

    /**
     * Retrieves verification information passed by OnboardingActivity.
     *
     * Checks whether the required identification, role, and
     * verification request identifier are available.
     *
     * @return True if the required information is present;
     *         otherwise, false.
     */
    private boolean readIntentExtras() {

        Intent intent = getIntent();

        identificationNumber =
                intent.getStringExtra(EXTRA_ID);

        role = intent.getStringExtra(EXTRA_ROLE);

        requestId = intent.getStringExtra(EXTRA_REQUEST_ID);

        maskedEmail =
                intent.getStringExtra(EXTRA_MASKED_EMAIL);

        return identificationNumber != null
                && role != null
                && requestId != null
                && !requestId.isEmpty();
    }

    /**
     * Initializes backend, authentication, session management,
     * and verification presentation dependencies.
     */
    private void initDependencies() {

        firebaseAuth = FirebaseAuth.getInstance();

        sessionManager = new UserSessionManager(this);

        otpApiRepository = new OtpApiRepository();

        verificationDialogController =
                new VerificationDialogController(this);

        verificationTimingController =
                new VerificationTimingController(this);
    }

    /**
     * Initializes interface components and controllers
     * responsible for OTP input and countdown presentation.
     */
    private void initViews() {

        otpInputController = new OtpInputController(
                findViewById(R.id.etOtp1),
                findViewById(R.id.etOtp2),
                findViewById(R.id.etOtp3),
                findViewById(R.id.etOtp4),
                findViewById(R.id.etOtp5),
                findViewById(R.id.etOtp6)
        );

        btnVerifyOtp = findViewById(R.id.btnVerifyOtp);
        btnResendOtp = findViewById(R.id.btnResendOtp);
        tvMaskedEmail = findViewById(R.id.tvMaskedEmail);

        countdownController =
                new OtpCountdownController(btnResendOtp);
    }

    /**
     * Initializes verification deadlines using the durations
     * received from OnboardingActivity.
     *
     * Restores previously saved request details and deadlines
     * when the activity is recreated, preventing the countdown
     * from restarting unnecessarily.
     *
     * @param savedInstanceState Previously saved activity state.
     */
    private void restoreVerificationState(
            Bundle savedInstanceState
    ) {

        // Initialize deadlines using backend-provided durations.
        countdownController.setDeadlines(
                getIntent().getIntExtra(
                        EXTRA_RESEND_AFTER,
                        DEFAULT_RESEND_AFTER
                ),
                getIntent().getIntExtra(
                        EXTRA_EXPIRES_IN,
                        DEFAULT_EXPIRES_IN
                )
        );

        if (savedInstanceState == null) return;

        // Restore the latest verification request.
        requestId = savedInstanceState.getString(
                EXTRA_REQUEST_ID,
                requestId
        );

        maskedEmail = savedInstanceState.getString(
                EXTRA_MASKED_EMAIL,
                maskedEmail
        );

        // Preserve the original deadlines during recreation.
        countdownController.restoreDeadlines(
                savedInstanceState.getLong(
                        KEY_RESEND_DEADLINE,
                        countdownController.getResendDeadline()
                ),
                savedInstanceState.getLong(
                        KEY_EXPIRY_DEADLINE,
                        countdownController.getExpiryDeadline()
                )
        );

        codeConsumed = savedInstanceState.getBoolean(
                KEY_CODE_CONSUMED,
                false
        );
    }

    /**
     * Registers listeners for verification, resend requests,
     * and back navigation.
     */
    private void initListeners() {

        findViewById(R.id.btnBack)
                .setOnClickListener(v -> handleBackNavigation());

        btnVerifyOtp.setOnClickListener(v -> verifyOtp());

        btnResendOtp.setOnClickListener(v -> resendOtp());

        // Apply the same navigation behavior to the system back button.
        getOnBackPressedDispatcher().addCallback(
                this,
                new OnBackPressedCallback(true) {

                    @Override
                    public void handleOnBackPressed() {

                        handleBackNavigation();
                    }
                }
        );
    }

    /**
     * Handles both interface and system back navigation.
     *
     * Prevents the user from leaving through these controls
     * while a verification operation is in progress.
     */
    private void handleBackNavigation() {

        if (!isBusy) {

            finish();
        }
    }

    /**
     * Updates the displayed masked institutional email address.
     *
     * Displays a fallback description when no masked email
     * address is available.
     */
    private void updateMaskedEmail() {

        tvMaskedEmail.setText(
                maskedEmail != null && !maskedEmail.isEmpty()
                        ? maskedEmail
                        : "Registered institutional email"
        );
    }

    /**
     * Validates the entered OTP before submitting it
     * to the verification backend.
     *
     * Prevents duplicate requests, expired OTP submissions,
     * consumed OTP submissions, and incomplete verification codes.
     */
    private void verifyOtp() {

        if (isBusy || codeConsumed) return;

        // Check the local expiration deadline.
        if (countdownController.isExpired()) {

            Toast.makeText(
                    this,
                    "Your verification code has expired. "
                            + "Please request a new code.",
                    Toast.LENGTH_LONG
            ).show();

            return;
        }

        // Ensure all six OTP digits have been entered.
        if (!otpInputController.isComplete()) {

            Toast.makeText(
                    this,
                    "Please enter the complete 6-digit code.",
                    Toast.LENGTH_SHORT
            ).show();

            otpInputController.focusFirstEmpty();

            return;
        }

        String otp = otpInputController.getOtp();

        long startTime = beginVerificationOperation();

        otpApiRepository.verifyOtp(
                identificationNumber,
                requestId,
                otp,
                new OtpApiRepository.ApiCallback<>() {

                    /**
                     * Processes the verification response
                     * received from the backend.
                     *
                     * @param result OTP verification response.
                     */
                    @Override
                    public void onSuccess(
                            OtpVerificationResult result
                    ) {

                        if (isFinishing() || isDestroyed()) return;

                        handleOtpVerificationResult(
                                result,
                                startTime
                        );
                    }

                    /**
                     * Displays a failure when the repository
                     * cannot complete the verification request.
                     *
                     * @param message Request failure message.
                     */
                    @Override
                    public void onFailure(String message) {

                        showFailureAfterMinimumLoading(
                                startTime,
                                message
                        );
                    }
                }
        );
    }

    /**
     * Processes the backend response to an OTP verification request.
     *
     * Handles rejected verification attempts, remaining attempt
     * information, consumed codes, and Firebase authentication tokens.
     *
     * @param result Response returned by the verification backend.
     * @param startTime Starting time of the verification operation.
     */
    private void handleOtpVerificationResult(
            OtpVerificationResult result,
            long startTime
    ) {

        if (!result.success) {

            String message = result.message.isEmpty()
                    ? "Verification failed."
                    : result.message;

            // Include remaining attempts when provided by the backend.
            if (result.remainingAttempts >= 0) {

                message += "\nRemaining attempts: "
                        + result.remainingAttempts;
            }

            // Prevent further submissions after attempts are exhausted.
            if (result.remainingAttempts == 0) {

                codeConsumed = true;
            }

            showFailureAfterMinimumLoading(
                    startTime,
                    message
            );

            return;
        }

        // A successful backend verification consumes the current OTP.
        codeConsumed = true;

        // Firebase authentication requires a valid custom token.
        if (result.customToken.isEmpty()) {

            showFailureAfterMinimumLoading(
                    startTime,
                    "Authentication token is missing. "
                            + "Please request a new code."
            );

            return;
        }

        authenticateUser(
                result.customToken,
                startTime
        );
    }

    /**
     * Authenticates the verified user using the custom Firebase
     * authentication token returned by the backend.
     *
     * Saves local session information only after successful
     * Firebase authentication.
     *
     * @param customToken Firebase custom authentication token.
     * @param startTime Starting time of the verification operation.
     */
    private void authenticateUser(
            String customToken,
            long startTime
    ) {

        firebaseAuth.signInWithCustomToken(customToken)
                .addOnCompleteListener(task -> {

                    if (isFinishing() || isDestroyed()) return;

                    if (!task.isSuccessful()
                            || firebaseAuth.getCurrentUser() == null) {

                        showFailureAfterMinimumLoading(
                                startTime,
                                "Authentication failed. "
                                        + "Please request a new code."
                        );

                        return;
                    }

                    handleAuthenticationSuccess(startTime);
                });
    }

    /**
     * Completes local session initialization after successful
     * Firebase authentication.
     *
     * Displays the verification success state after the
     * minimum loading duration has elapsed.
     *
     * @param startTime Starting time of the verification operation.
     */
    private void handleAuthenticationSuccess(long startTime) {

        // Save local identity details only after Firebase sign-in.
        sessionManager.saveUserSession(
                identificationNumber,
                role
        );

        verificationTimingController.runAfterMinimumLoading(
                startTime,
                this::showVerificationSuccess
        );
    }

    /**
     * Requests a replacement OTP after the resend cooldown ends.
     *
     * Prevents resend requests while another verification
     * operation is active.
     */
    private void resendOtp() {

        if (isBusy || !countdownController.canResend()) return;

        long startTime = beginVerificationOperation();

        otpApiRepository.requestOtp(
                identificationNumber,
                role,
                new OtpApiRepository.ApiCallback<>() {

                    /**
                     * Processes the replacement OTP response
                     * after the minimum loading duration.
                     *
                     * @param result OTP request response.
                     */
                    @Override
                    public void onSuccess(OtpRequestResult result) {

                        verificationTimingController
                                .runAfterMinimumLoading(
                                        startTime,
                                        () -> handleOtpResendResult(result)
                                );
                    }

                    /**
                     * Displays a failure when the repository
                     * cannot complete the resend request.
                     *
                     * @param message Request failure message.
                     */
                    @Override
                    public void onFailure(String message) {

                        showFailureAfterMinimumLoading(
                                startTime,
                                message
                        );
                    }
                }
        );
    }

    /**
     * Processes the backend response to an OTP resend request.
     *
     * Replaces the previous verification request, resets
     * countdown deadlines, clears the OTP input, and restores
     * the availability of verification controls.
     *
     * @param result Response returned by the OTP backend.
     */
    private void handleOtpResendResult(OtpRequestResult result) {

        // Ensure that the backend accepted the resend request.
        if (!result.success) {

            showFailure(
                    result.message.isEmpty()
                            ? "Unable to resend code."
                            : result.message
            );

            return;
        }

        // Ensure the replacement request contains the required details.
        if (result.requestId.isEmpty()
                || result.maskedEmail.isEmpty()) {

            showFailure("Invalid verification response.");

            return;
        }

        // Replace the previous verification request.
        requestId = result.requestId;
        maskedEmail = result.maskedEmail;
        codeConsumed = false;

        // Initialize the replacement OTP deadlines.
        countdownController.setDeadlines(
                result.resendAfter,
                result.expiresIn
        );

        updateMaskedEmail();

        otpInputController.clear();

        verificationDialogController.dismiss();

        setBusy(false);

        countdownController.startResendCountdown();

        Toast.makeText(
                this,
                "A new verification code has been sent.",
                Toast.LENGTH_SHORT
        ).show();
    }

    /**
     * Initializes the shared loading state used by OTP
     * verification and resend operations.
     *
     * Disables conflicting controls, displays the loading
     * spinner, and records the operation's starting time.
     *
     * @return Starting time of the verification operation.
     */
    private long beginVerificationOperation() {

        setBusy(true);

        verificationDialogController.showSpinnerOnly();

        return verificationTimingController.recordStartTime();
    }

    /**
     * Updates the activity's verification busy state.
     *
     * Synchronizes the verification and navigation controls
     * with the countdown controller's resend availability.
     *
     * @param busy Whether a verification operation is active.
     */
    private void setBusy(boolean busy) {

        isBusy = busy;

        btnVerifyOtp.setEnabled(!busy && !codeConsumed);

        findViewById(R.id.btnBack).setEnabled(!busy);

        countdownController.setBusy(busy);
    }

    /**
     * Schedules a verification failure message after the
     * minimum loading duration has elapsed.
     *
     * Provides a shared failure handling entry point for
     * verification, resend, and authentication operations.
     *
     * @param startTime Starting time of the verification operation.
     * @param message Failure message to display.
     */
    private void showFailureAfterMinimumLoading(
            long startTime,
            String message
    ) {

        verificationTimingController.runAfterMinimumLoading(
                startTime,
                () -> showFailure(message)
        );
    }

    /**
     * Displays a verification failure and automatically
     * dismisses the dialog after the configured duration.
     *
     * Clears the entered OTP and restores available controls
     * so the user can retry or request a replacement code.
     *
     * @param message Failure message to display.
     */
    private void showFailure(String message) {

        verificationDialogController.showFailure(message);

        verificationTimingController.runAfterFailureDisplay(() -> {

            verificationDialogController.dismiss();

            otpInputController.clear();

            setBusy(false);
        });
    }

    /**
     * Displays the successful verification state.
     *
     * Navigates to MainActivity after the configured
     * success display duration has elapsed.
     */
    private void showVerificationSuccess() {

        verificationDialogController.showSuccess();

        verificationTimingController.runAfterSuccessDisplay(() -> {

            verificationDialogController.dismiss();

            navigateToMain();
        });
    }

    /**
     * Opens the main emergency reporting activity.
     *
     * Clears the onboarding and OTP verification activities
     * from the task to prevent returning to them through
     * back navigation after successful authentication.
     */
    private void navigateToMain() {

        Intent intent = new Intent(this, MainActivity.class);

        intent.setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TASK
        );

        startActivity(intent);

        finish();
    }

    /**
     * Preserves the current verification request and deadlines
     * before Android recreates the activity.
     *
     * @param outState Bundle containing the saved activity state.
     */
    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {

        super.onSaveInstanceState(outState);

        outState.putString(EXTRA_REQUEST_ID, requestId);
        outState.putString(EXTRA_MASKED_EMAIL, maskedEmail);

        if (countdownController != null) {

            outState.putLong(
                    KEY_RESEND_DEADLINE,
                    countdownController.getResendDeadline()
            );

            outState.putLong(
                    KEY_EXPIRY_DEADLINE,
                    countdownController.getExpiryDeadline()
            );
        }

        outState.putBoolean(KEY_CODE_CONSUMED, codeConsumed);
    }

    /**
     * Releases countdown and verification timing resources
     * when the activity is destroyed.
     *
     * Prevents pending timer and handler callbacks from
     * updating an obsolete activity interface.
     */
    @Override
    protected void onDestroy() {

        if (countdownController != null) {

            countdownController.release();
        }

        if (verificationTimingController != null) {

            verificationTimingController.release();
        }

        if (verificationDialogController != null) {

            verificationDialogController.dismiss();
        }

        super.onDestroy();
    }
}
