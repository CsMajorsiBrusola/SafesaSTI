package com.example.myapplication;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.splashscreen.SplashScreen;

import com.example.myapplication.data.UserSessionManager;
import com.example.myapplication.model.OnboardingValidator;
import com.example.myapplication.ui.OnboardingDialogController;

public class OnboardingActivity extends AppCompatActivity {

    private static final String KEY_TERMS_ACCEPTED = "terms_accepted";

    private UserSessionManager sessionManager;
    private OnboardingDialogController dialogController;
    private EditText etSpecialId;
    private RadioGroup rgRole;
    private boolean termsAccepted;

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
        bindViewsAndControllers(savedInstanceState);
    }

    private void bindViewsAndControllers(Bundle savedInstanceState) {
        etSpecialId = findViewById(R.id.etSpecialId);
        rgRole = findViewById(R.id.rgRole);
        Button btnReadTerms = findViewById(R.id.btnReadTerms);
        Button btnContinue = findViewById(R.id.btnContinue);

        termsAccepted = savedInstanceState != null
                && savedInstanceState.getBoolean(KEY_TERMS_ACCEPTED);

        dialogController = new OnboardingDialogController(this, new OnboardingDialogController.OnboardingDialogListener() {
            @Override
            public void onTermsAccepted() {
                termsAccepted = true;
                validateAndConfirm();
            }

            @Override
            public void onDetailsConfirmed(String id, String role) {
                sessionManager.saveUserSession(id, role);
                navigateToMain();
            }

            @Override
            public void onDetailsRejected() {
                etSpecialId.requestFocus();
                etSpecialId.setSelection(etSpecialId.getText().length());
            }
        });

        btnReadTerms.setOnClickListener(v -> dialogController.showTermsDialog(termsAccepted));
        btnContinue.setOnClickListener(v -> validateAndConfirm());
    }

    private void validateAndConfirm() {
        String idInput = etSpecialId.getText().toString().trim();
        String validationError = OnboardingValidator.validateId(idInput);

        if (validationError != null) {
            etSpecialId.setError(validationError);
            etSpecialId.requestFocus();
            return;
        }

        if (!termsAccepted) {
            dialogController.showTermsDialog(false);
            return;
        }

        String selectedRole = rgRole.getCheckedRadioButtonId() == R.id.rbTeacher
                ? "Teacher"
                : "Student";

        dialogController.showIdConfirmationDialog(idInput, selectedRole);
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