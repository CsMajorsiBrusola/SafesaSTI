package com.example.myapplication;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Button;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.splashscreen.SplashScreen;

import com.example.myapplication.data.UserSessionManager;
import com.example.myapplication.model.UserRole;
import com.example.myapplication.ui.OnboardingDialogController;
import com.example.myapplication.ui.OnboardingFormController;

public class OnboardingActivity extends AppCompatActivity {

    private static final String KEY_TERMS_ACCEPTED = "terms_accepted";

    private UserSessionManager sessionManager;
    private OnboardingFormController formController;
    private OnboardingDialogController dialogController;
    private boolean termsAccepted;
    private boolean autoProceedAfterTerms;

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
                sessionManager.saveUserSession(id, role);
                navigateToMain();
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
}