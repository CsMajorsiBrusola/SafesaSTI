package com.safesasti.app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Button;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.splashscreen.SplashScreen;

import com.google.firebase.auth.FirebaseAuth;
import com.safesasti.app.data.OtpApiRepository;
import com.safesasti.app.data.UserSessionManager;
import com.safesasti.app.model.OtpRequestResult;
import com.safesasti.app.model.UserRole;
import com.safesasti.app.ui.OnboardingDialogController;
import com.safesasti.app.ui.OnboardingFormController;
import com.safesasti.app.ui.VerificationDialogController;
import com.safesasti.app.ui.VerificationTimingController;

/**
 * Coordinates the onboarding and initial identity verification process.
 *
 * Responsible for checking existing sessions, validating user details,
 * managing terms acceptance, requesting OTP verification, and
 * navigating to the appropriate activity.
 *
 * Delegates input handling, dialog presentation, verification timing,
 * session management, and backend communication to their respective
 * components.
 */
public class OnboardingActivity extends AppCompatActivity {

    // Key used to preserve terms acceptance during activity recreation.
    private static final String KEY_TERMS_ACCEPTED = "terms_accepted";

    // Request code for microphone permission.
    private static final int MICROPHONE_PERMISSION_REQUEST_CODE = 100;

    // Controllers responsible for onboarding interface components.
    private VerificationDialogController verificationDialogController;
    private VerificationTimingController verificationTimingController;
    private OnboardingFormController formController;
    private OnboardingDialogController dialogController;

    // Repository responsible for OTP backend communication.
    private OtpApiRepository otpApiRepository;

    // Tracks whether the user has accepted the terms and conditions.
    private boolean termsAccepted;

    // Determines whether validation should resume after terms acceptance.
    private boolean autoProceedAfterTerms;

    // Prevents overlapping verification operations.
    private boolean isVerifying = false;

    /**
     * Initializes the activity and determines whether onboarding
     * is required.
     *
     * @param savedInstanceState Previously saved activity state.
     */
    @Override
    protected void onCreate(Bundle savedInstanceState) {

        SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);

        // Skip onboarding when a registered session already exists.
        if (handleExistingSession()) {
            return;
        }

        setContentView(R.layout.activity_onboarding);

        otpApiRepository = new OtpApiRepository();

        initControllers(savedInstanceState);
        setupButtonListeners();
        requestMicrophonePermission();
    }

    /**
     * Checks whether an existing authenticated session can be reused.
     *
     * Clears incomplete authenticated sessions before allowing
     * the onboarding process to continue.
     *
     * @return True if navigation to MainActivity was initiated;
     *         otherwise, false.
     */
    private boolean handleExistingSession() {

        FirebaseAuth firebaseAuth = FirebaseAuth.getInstance();

        UserSessionManager sessionManager =
                new UserSessionManager(this);

        if (sessionManager.isUserRegistered()) {

            navigateToMain();
            return true;
        }

        // Clear authentication when no matching local session exists.
        if (firebaseAuth.getCurrentUser() != null) {

            sessionManager.clearSession();
        }

        return false;
    }

    /**
     * Requests microphone permission when it has not already
     * been granted.
     *
     * Microphone access is required for emergency voice recordings.
     */
    private void requestMicrophonePermission() {

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {

            requestPermissions(
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    MICROPHONE_PERMISSION_REQUEST_CODE
            );
        }
    }

    /**
     * Initializes the onboarding form, dialog, and timing controllers.
     *
     * Restore terms acceptance and connects dialog callbacks
     * to the appropriate activity functions.
     *
     * @param savedInstanceState Previously saved activity state.
     */
    private void initControllers(Bundle savedInstanceState) {

        // Restore terms acceptance after activity recreation.
        termsAccepted = savedInstanceState != null
                && savedInstanceState.getBoolean(KEY_TERMS_ACCEPTED);

        formController = new OnboardingFormController(
                findViewById(R.id.etSpecialId),
                findViewById(R.id.rgRole)
        );

        verificationDialogController =
                new VerificationDialogController(this);

        verificationTimingController =
                new VerificationTimingController(this);

        dialogController = new OnboardingDialogController(
                this,
                new OnboardingDialogController.OnboardingDialogListener() {

                    /**
                     * Handles successful terms acceptance.
                     */
                    @Override
                    public void onTermsAccepted() {

                        handleTermsAccepted();
                    }

                    /**
                     * Requests an OTP after the user confirms
                     * their identification details.
                     *
                     * @param id Confirmed identification number.
                     * @param role Confirmed institutional role.
                     */
                    @Override
                    public void onDetailsConfirmed(
                            String id,
                            String role
                    ) {

                        requestOtp(id, role);
                    }

                    /**
                     * Returns focus to the identification input
                     * when the user chooses to edit their details.
                     */
                    @Override
                    public void onDetailsRejected() {

                        formController.focusEndOfInput();
                    }
                }
        );
    }

    /**
     * Registers click listeners for the onboarding buttons.
     *
     * Allows users to review the terms and conditions or
     * proceed with identification validation.
     */
    private void setupButtonListeners() {

        Button btnReadTerms = findViewById(R.id.btnReadTerms);
        Button btnContinue = findViewById(R.id.btnContinue);

        btnReadTerms.setOnClickListener(v -> {

            if (isVerifying) return;

            // Manually opening the terms should not automatically
            // advance the onboarding process after acceptance.
            autoProceedAfterTerms = false;

            dialogController.showTermsDialog(termsAccepted);
        });

        btnContinue.setOnClickListener(v -> validateAndConfirm());
    }

    /**
     * Updates the terms acceptance state and resumes validation
     * when acceptance was required by the Continue button.
     */
    private void handleTermsAccepted() {

        termsAccepted = true;

        if (autoProceedAfterTerms) {

            autoProceedAfterTerms = false;
            validateAndConfirm();
        }
    }

    /**
     * Validates the selected institutional role, identification
     * number, and terms acceptance before requesting confirmation.
     */
    private void validateAndConfirm() {

        if (isVerifying) return;

        UserRole role = formController.getSelectedRole();

        // Ensure that an institutional role has been selected.
        if (role == null) {

            Toast.makeText(
                    this,
                    "Please select whether you are a Student or Faculty member.",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        // Validate the identification number according to the role.
        String idInput = formController.getIdInput();
        String validationError = role.validate(idInput);

        if (validationError != null) {

            formController.showInputError(validationError);
            return;
        }

        // Require terms acceptance before identity confirmation.
        if (!termsAccepted) {

            autoProceedAfterTerms = true;
            dialogController.showTermsDialog(false);

            return;
        }

        // Allow the user to review their details before requesting an OTP.
        dialogController.showIdConfirmationDialog(
                idInput,
                role.label
        );
    }

    /**
     * Requests an OTP from the verification backend using
     * the confirmed identification number and institutional role.
     *
     * Delegates verification delays to the shared timing controller.
     *
     * @param id Confirmed identification number.
     * @param role Confirmed institutional role.
     */
    private void requestOtp(String id, String role) {

        if (isVerifying) return;

        isVerifying = true;

        verificationDialogController.showLoading();

        // Record the beginning of the verification loading state.
        long startTime =
                verificationTimingController.recordStartTime();

        otpApiRepository.requestOtp(
                id,
                role,
                new OtpApiRepository.ApiCallback<>() {

                    /**
                     * Processes the backend response after
                     * the minimum loading duration.
                     *
                     * @param result OTP request response.
                     */
                    @Override
                    public void onSuccess(OtpRequestResult result) {

                        verificationTimingController
                                .runAfterMinimumLoading(
                                        startTime,
                                        () -> handleOtpRequestResult(
                                                id,
                                                role,
                                                result
                                        )
                                );
                    }

                    /**
                     * Displays a verification failure after
                     * the minimum loading duration.
                     *
                     * @param message Request failure message.
                     */
                    @Override
                    public void onFailure(String message) {

                        verificationTimingController
                                .runAfterMinimumLoading(
                                        startTime,
                                        () -> showVerificationFailure(message)
                                );
                    }
                }
        );
    }

    /**
     * Processes the response received from an OTP request.
     *
     * Ensures that the backend accepted the request and returned
     * the required verification details before opening OtpActivity.
     *
     * @param id Confirmed identification number.
     * @param role Confirmed institutional role.
     * @param result Response returned by the OTP repository.
     */
    private void handleOtpRequestResult(
            String id,
            String role,
            OtpRequestResult result
    ) {

        // A received response does not necessarily indicate
        // that the backend accepted the OTP request.
        if (!result.success) {

            String message = result.message.isEmpty()
                    ? "Unable to verify your details."
                    : result.message;

            showVerificationFailure(message);

            return;
        }

        // Ensure that the required verification details are present.
        if (result.requestId.isEmpty()
                || result.maskedEmail.isEmpty()) {

            showVerificationFailure(
                    "Invalid verification response. "
                            + "Please try again."
            );

            return;
        }

        // Complete the loading state before opening OTP verification.
        verificationDialogController.dismiss();

        isVerifying = false;

        navigateToOtp(id, role, result);
    }

    /**
     * Displays a verification failure message and automatically
     * dismisses the dialog after the configured failure duration.
     *
     * Releases the verification guard so the user can correct
     * their details or retry the request.
     *
     * @param message Failure message to display.
     */
    private void showVerificationFailure(String message) {

        verificationDialogController.showFailure(message);

        verificationTimingController.runAfterFailureDisplay(() -> {

            verificationDialogController.dismiss();

            isVerifying = false;
        });
    }

    /**
     * Opens the OTP verification activity and transfers
     * the information required to complete verification.
     *
     * @param id Confirmed identification number.
     * @param role Confirmed institutional role.
     * @param result Successful OTP request response.
     */
    private void navigateToOtp(
            String id,
            String role,
            OtpRequestResult result
    ) {

        Intent intent = new Intent(this, OtpActivity.class);

        intent.putExtra(OtpActivity.EXTRA_ID, id);
        intent.putExtra(OtpActivity.EXTRA_ROLE, role);

        intent.putExtra(
                OtpActivity.EXTRA_MASKED_EMAIL,
                result.maskedEmail
        );

        intent.putExtra(
                OtpActivity.EXTRA_REQUEST_ID,
                result.requestId
        );

        intent.putExtra(
                OtpActivity.EXTRA_EXPIRES_IN,
                result.expiresIn
        );

        intent.putExtra(
                OtpActivity.EXTRA_RESEND_AFTER,
                result.resendAfter
        );

        startActivity(intent);
    }

    /**
     * Opens the main emergency reporting activity and
     * removes onboarding from the activity back stack.
     */
    private void navigateToMain() {

        startActivity(new Intent(this, MainActivity.class));

        finish();
    }

    /**
     * Preserves terms acceptance before Android recreates
     * the activity.
     *
     * @param outState Bundle containing the saved activity state.
     */
    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {

        super.onSaveInstanceState(outState);

        outState.putBoolean(KEY_TERMS_ACCEPTED, termsAccepted);
    }

    /**
     * Releases verification-related resources when
     * the activity is destroyed.
     *
     * Cancels pending verification actions and dismisses
     * the verification dialog.
     */
    @Override
    protected void onDestroy() {

        if (verificationTimingController != null) {

            verificationTimingController.release();
        }

        if (verificationDialogController != null) {

            verificationDialogController.dismiss();
        }

        super.onDestroy();
    }
}
