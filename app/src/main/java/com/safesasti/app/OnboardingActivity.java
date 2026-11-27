package com.safesasti.app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.Button;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.splashscreen.SplashScreen;
import android.util.Log;

import com.safesasti.app.data.SchoolDirectoryRepository;
import com.safesasti.app.data.UserSessionManager;
import com.safesasti.app.model.UserRole;
import com.safesasti.app.ui.OnboardingDialogController;
import com.safesasti.app.ui.OnboardingFormController;
import com.safesasti.app.ui.VerificationDialogController;

public class OnboardingActivity extends AppCompatActivity {

    private static final String KEY_TERMS_ACCEPTED = "terms_accepted";
    private VerificationDialogController verificationDialogController;
    private UserSessionManager sessionManager;
    private OnboardingFormController formController;
    private OnboardingDialogController dialogController;
    private boolean termsAccepted;
    private boolean autoProceedAfterTerms;
    private SchoolDirectoryRepository schoolDirectoryRepository;
    private boolean isVerifying = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);

        sessionManager = new UserSessionManager(this);
        if (sessionManager.isUserRegistered()) {
            navigateToMain();
            return;
        }

        setContentView(R.layout.activity_onboarding);

        schoolDirectoryRepository = new SchoolDirectoryRepository();

        initControllers(savedInstanceState);

        sessionManager = new UserSessionManager(this);

        if (sessionManager.isUserRegistered()) {
            navigateToMain();
            return;
        }

        setContentView(R.layout.activity_onboarding);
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

        verificationDialogController = new VerificationDialogController(this);

        dialogController = new OnboardingDialogController(this, new OnboardingDialogController.OnboardingDialogListener() {
            @Override
            public void onTermsAccepted() {
                termsAccepted = true;
                if (autoProceedAfterTerms) {
                    autoProceedAfterTerms = false;
                    validateAndConfirm();
                }
            }

            @Override
            public void onDetailsConfirmed(String id, String role) {
                verifySchoolDirectory(id, role);
            }

            @Override
            public void onDetailsRejected() {
                formController.focusEndOfInput();
            }
        });

        Button btnReadTerms = findViewById(R.id.btnReadTerms);
        Button btnContinue = findViewById(R.id.btnContinue);

        btnReadTerms.setOnClickListener(v -> {
            autoProceedAfterTerms = false;
            dialogController.showTermsDialog(termsAccepted);
        });

        btnContinue.setOnClickListener(v -> validateAndConfirm());
    }

    private void validateAndConfirm() {
        UserRole role = formController.getSelectedRole();
        if (role == null) {
            Toast.makeText(this, "Please select whether you are a Student or Teacher.", Toast.LENGTH_SHORT).show();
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

        dialogController.showIdConfirmationDialog(idInput, role.label);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(KEY_TERMS_ACCEPTED, termsAccepted);
    }

    private void navigateToMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    private void verifySchoolDirectory(String id, String role) {

        if (isVerifying) return;

        isVerifying = true;

        verificationDialogController.showLoading();

        long startTime = SystemClock.elapsedRealtime();
        long minimumLoadingTime = 800;

        schoolDirectoryRepository.findById(id)
                .addOnSuccessListener(this, document -> {

                    long elapsed = SystemClock.elapsedRealtime() - startTime;
                    long remaining = Math.max(0, minimumLoadingTime - elapsed);

                    verificationHandler.postDelayed(() -> {

                        if (!document.exists()) {

                            verificationDialogController.showFailure(
                                    "Identification number not found."
                            );

                            dismissVerificationDialog();

                        } else if (!role.equals(document.getString("role"))) {

                            verificationDialogController.showFailure(
                                    "Identification number and role do not match."
                            );

                            dismissVerificationDialog();

                        } else {

                            verificationDialogController.showSuccess();

                            verificationHandler.postDelayed(() -> {

                                verificationDialogController.dismiss();

                                sessionManager.saveUserSession(id, role);

                                isVerifying = false;

                                navigateToMain();

                            }, 700);
                        }

                    }, remaining);

                })
                .addOnFailureListener(this, e -> {

                    long elapsed = SystemClock.elapsedRealtime() - startTime;
                    long remaining = Math.max(0, minimumLoadingTime - elapsed);

                    verificationHandler.postDelayed(() -> {

                        Log.e("SchoolDirectory", "Verification failed", e);

                        verificationDialogController.showFailure(
                                "Unable to verify your details. Please try again."
                        );

                        dismissVerificationDialog();

                    }, remaining);
                });
    }

    private final android.os.Handler verificationHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());

    private void dismissVerificationDialog() {

        verificationHandler.postDelayed(() -> {

            verificationDialogController.dismiss();
            isVerifying = false;

        }, 1500);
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