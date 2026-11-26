package com.example.myapplication;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.Toast;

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
        bindViewsAndControllers(savedInstanceState);
    }

    private void bindViewsAndControllers(Bundle savedInstanceState) {
        etSpecialId = findViewById(R.id.etSpecialId);
        rgRole = findViewById(R.id.rgRole);
        Button btnReadTerms = findViewById(R.id.btnReadTerms);
        Button btnContinue = findViewById(R.id.btnContinue);

        termsAccepted = savedInstanceState != null
                && savedInstanceState.getBoolean(KEY_TERMS_ACCEPTED);

        // 1. Apply initial keyboard and length rules based on the default checked radio button
        applyRoleInputRules(rgRole.getCheckedRadioButtonId());

        // 2. Switch keyboard and length rules immediately when toggling Student / Teacher
        rgRole.setOnCheckedChangeListener((group, checkedId) -> {
            etSpecialId.setText("");
            applyRoleInputRules(checkedId);
        });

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
                etSpecialId.requestFocus();
                etSpecialId.setSelection(etSpecialId.getText().length());
            }
        });

        btnReadTerms.setOnClickListener(v -> {
            autoProceedAfterTerms = false;
            dialogController.showTermsDialog(termsAccepted);
        });

        btnContinue.setOnClickListener(v -> validateAndConfirm());
    }

    private void applyRoleInputRules(int checkedId) {
        etSpecialId.setError(null);

        if (checkedId == R.id.rbTeacher) {
            etSpecialId.setHint("e.g., ORT1234");
            etSpecialId.setInputType(
                    android.text.InputType.TYPE_CLASS_TEXT
                            | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                            | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            );
            etSpecialId.setFilters(new android.text.InputFilter[]{
                    new android.text.InputFilter.AllCaps(),
                    new android.text.InputFilter.LengthFilter(7)
            });
        } else {
            etSpecialId.setHint("e.g. 02000395273");
            etSpecialId.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            etSpecialId.setFilters(new android.text.InputFilter[]{
                    new android.text.InputFilter.LengthFilter(11)
            });
        }
    }

    private void validateAndConfirm() {
        int checkedId = rgRole.getCheckedRadioButtonId();
        String idInput = etSpecialId.getText().toString().trim();

        // 1. Check if no role radio button is selected
        if (checkedId == -1) {
            Toast.makeText(this, "Please select whether you are a Student or Teacher.", Toast.LENGTH_SHORT).show();
            return;
        }

        // 2. Check if the ID field is empty
        if (idInput.isEmpty()) {
            etSpecialId.setError(checkedId == R.id.rbTeacher
                    ? "Faculty ID is required."
                    : "Student ID is required.");
            etSpecialId.requestFocus();
            return;
        }

        // 3. Run role-specific format validation
        if (checkedId == R.id.rbTeacher) {
            String teacherError = OnboardingValidator.validateTeacherId(idInput);
            if (teacherError != null) {
                etSpecialId.setError(teacherError);
                etSpecialId.requestFocus();
                return;
            }
        } else {
            String studentError = OnboardingValidator.validateStudentId(idInput);
            if (studentError != null) {
                etSpecialId.setError(studentError);
                etSpecialId.requestFocus();
                return;
            }
        }

        // 4. If user hasn't accepted T&C yet, show it and auto-proceed once accepted
        if (!termsAccepted) {
            autoProceedAfterTerms = true;
            dialogController.showTermsDialog(false);
            return;
        }

        // 5. Show confirmation dialog
        String selectedRole = (checkedId == R.id.rbTeacher) ? "Teacher" : "Student";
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