package com.safesasti.app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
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

public class OnboardingActivity extends AppCompatActivity {

    private static final String KEY_TERMS_ACCEPTED = "terms_accepted";

    private static final long MINIMUM_LOADING_TIME = 800;
    private static final long FAILURE_DISPLAY_TIME = 1500;

    private VerificationDialogController verificationDialogController;
    private OnboardingFormController formController;
    private OnboardingDialogController dialogController;

    private FirebaseAuth firebaseAuth;
    private OtpApiRepository otpApiRepository;

    private boolean termsAccepted;
    private boolean autoProceedAfterTerms;
    private boolean isVerifying = false;

    private final Handler verificationHandler =
            new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);

        firebaseAuth = FirebaseAuth.getInstance();

        // Check for an existing authenticated session
        UserSessionManager sessionManager =
                new UserSessionManager(this);

        if (sessionManager.isUserRegistered()) {
            navigateToMain();
            return;
        }

        if (firebaseAuth.getCurrentUser() != null) {
            sessionManager.clearSession();
        }

        setContentView(R.layout.activity_onboarding);

        otpApiRepository = new OtpApiRepository();

        initControllers(savedInstanceState);

        // Request microphone permission if not already granted
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {

            requestPermissions(
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    100
            );
        }
    }

    private void initControllers(Bundle savedInstanceState) {

        termsAccepted = savedInstanceState != null
                && savedInstanceState.getBoolean(KEY_TERMS_ACCEPTED);

        formController = new OnboardingFormController(
                findViewById(R.id.etSpecialId),
                findViewById(R.id.rgRole)
        );

        verificationDialogController =
                new VerificationDialogController(this);

        dialogController = new OnboardingDialogController(
                this,
                new OnboardingDialogController.OnboardingDialogListener() {

                    @Override
                    public void onTermsAccepted() {

                        termsAccepted = true;

                        if (autoProceedAfterTerms) {

                            autoProceedAfterTerms = false;
                            validateAndConfirm();
                        }
                    }

                    @Override
                    public void onDetailsConfirmed(
                            String id,
                            String role
                    ) {

                        requestOtp(id, role);
                    }

                    @Override
                    public void onDetailsRejected() {

                        formController.focusEndOfInput();
                    }
                }
        );

        Button btnReadTerms = findViewById(R.id.btnReadTerms);
        Button btnContinue = findViewById(R.id.btnContinue);

        btnReadTerms.setOnClickListener(v -> {

            if (isVerifying) return;

            autoProceedAfterTerms = false;
            dialogController.showTermsDialog(termsAccepted);
        });

        btnContinue.setOnClickListener(v -> validateAndConfirm());
    }

    private void validateAndConfirm() {

        if (isVerifying) return;

        UserRole role = formController.getSelectedRole();

        if (role == null) {

            Toast.makeText(
                    this,
                    "Please select whether you are a Student or Faculty member.",
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        String idInput = formController.getIdInput();
        String validationError = role.validate(idInput);

        if (validationError != null) {

            formController.showInputError(validationError);
            return;
        }

        if (!termsAccepted) {

            autoProceedAfterTerms = true;
            dialogController.showTermsDialog(false);

            return;
        }

        dialogController.showIdConfirmationDialog(
                idInput,
                role.label
        );
    }

    private void requestOtp(String id, String role) {

        if (isVerifying) return;

        isVerifying = true;

        verificationDialogController.showLoading();

        long startTime = SystemClock.elapsedRealtime();

        otpApiRepository.requestOtp(
                id,
                role,
                new OtpApiRepository.ApiCallback<>() {

                    @Override
                    public void onSuccess(OtpRequestResult result) {

                        runAfterMinimumLoading(startTime, () -> {

                            if (!result.success) {

                                String message = result.message.isEmpty()
                                        ? "Unable to verify your details."
                                        : result.message;

                                showVerificationFailure(message);

                                return;
                            }

                            // Ensure the backend returned valid OTP details
                            if (result.requestId.isEmpty()
                                    || result.maskedEmail.isEmpty()) {

                                showVerificationFailure(
                                        "Invalid verification response. "
                                                + "Please try again."
                                );

                                return;
                            }

                            verificationDialogController.dismiss();

                            isVerifying = false;

                            navigateToOtp(id, role, result);
                        });
                    }

                    @Override
                    public void onFailure(String message) {

                        runAfterMinimumLoading(startTime, () ->
                                showVerificationFailure(message)
                        );
                    }
                }
        );
    }

    private void runAfterMinimumLoading(
            long startTime,
            Runnable action
    ) {

        if (isFinishing() || isDestroyed()) return;

        long elapsed = SystemClock.elapsedRealtime() - startTime;

        long remaining = Math.max(
                0,
                MINIMUM_LOADING_TIME - elapsed
        );

        verificationHandler.postDelayed(() -> {

            if (isFinishing() || isDestroyed()) return;

            action.run();

        }, remaining);
    }

    private void showVerificationFailure(String message) {

        verificationDialogController.showFailure(message);

        dismissVerificationDialog();
    }

    private void dismissVerificationDialog() {

        verificationHandler.postDelayed(() -> {

            if (isFinishing() || isDestroyed()) return;

            verificationDialogController.dismiss();

            isVerifying = false;

        }, FAILURE_DISPLAY_TIME);
    }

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

    private void navigateToMain() {

        startActivity(new Intent(this, MainActivity.class));

        finish();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {

        super.onSaveInstanceState(outState);

        outState.putBoolean(KEY_TERMS_ACCEPTED, termsAccepted);
    }

    @Override
    protected void onDestroy() {

        verificationHandler.removeCallbacksAndMessages(null);

        if (verificationDialogController != null) {

            verificationDialogController.dismiss();
        }

        super.onDestroy();
    }
}