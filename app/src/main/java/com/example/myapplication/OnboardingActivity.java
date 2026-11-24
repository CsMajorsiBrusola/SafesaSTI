package com.example.myapplication;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.myapplication.data.UserSessionManager;

public class OnboardingActivity extends AppCompatActivity {

    private static final String KEY_TERMS_ACCEPTED = "terms_accepted";

    private UserSessionManager sessionManager;
    private EditText etSpecialId;
    private RadioGroup rgRole;
    private Button btnReadTerms;
    private boolean termsAccepted;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = new UserSessionManager(this);
        if (sessionManager.isUserRegistered()) {
            navigateToMain();
            return;
        }

        setContentView(R.layout.activity_onboarding);

        etSpecialId = findViewById(R.id.etSpecialId);
        rgRole = findViewById(R.id.rgRole);
        btnReadTerms = findViewById(R.id.btnReadTerms);
        Button btnContinue = findViewById(R.id.btnContinue);

        termsAccepted = savedInstanceState != null
                && savedInstanceState.getBoolean(KEY_TERMS_ACCEPTED);
        updateTermsButton();

        btnReadTerms.setOnClickListener(v -> showTerms());
        btnContinue.setOnClickListener(v -> validateAndConfirm());
    }

    private void showTerms() {
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.terms_title)
                .setMessage(R.string.terms_body);

        if (termsAccepted) {
            dialog.setPositiveButton(R.string.close_terms, null);
        } else {
            dialog.setNegativeButton(android.R.string.cancel, null);
            dialog.setPositiveButton(R.string.agree_to_terms, (ignored, which) -> {
                termsAccepted = true;
                updateTermsButton();
                validateAndConfirm(); // Opens ID confirmation if the ID is valid.
            });
        }

        dialog.show();
    }

    private void updateTermsButton() {
        btnReadTerms.setText(termsAccepted
                ? R.string.terms_accepted
                : R.string.read_and_accept_terms);
    }

    private void validateAndConfirm() {
        String idInput = etSpecialId.getText().toString().trim();

        if (TextUtils.isEmpty(idInput)) {
            etSpecialId.setError("Identification number is required");
            etSpecialId.requestFocus();
            return;
        }

        if (idInput.length() < 6) {
            etSpecialId.setError("Please enter a valid identification number");
            etSpecialId.requestFocus();
            return;
        }

        if (!termsAccepted) {
            showTerms();
            return;
        }

        String selectedRole = rgRole.getCheckedRadioButtonId() == R.id.rbTeacher
                ? "Teacher"
                : "Student";

        showIdConfirmation(idInput, selectedRole);
    }

    private void showIdConfirmation(String id, String role) {
        String message = "You entered " + id + " as your identification number "
                + "and selected " + role + " as your role. "
                + "Are these details correct?";

        new AlertDialog.Builder(this)
                .setTitle("Confirm your identification details")
                .setMessage(message)
                .setNegativeButton("Go back", (dialog, which) -> {
                    etSpecialId.requestFocus();
                    etSpecialId.setSelection(etSpecialId.getText().length());
                })
                .setPositiveButton("Confirm", (dialog, which) -> {
                    sessionManager.saveUserSession(id, role);
                    navigateToMain();
                })
                .show();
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