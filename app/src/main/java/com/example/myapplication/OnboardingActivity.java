package com.example.myapplication;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;
import androidx.appcompat.app.AppCompatActivity;
import com.example.myapplication.data.UserSessionManager;

public class OnboardingActivity extends AppCompatActivity {

    private UserSessionManager sessionManager;
    private EditText etSpecialId;
    private RadioGroup rgRole;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = new UserSessionManager(this);

        // Skip onboarding immediately if ID is already saved
        if (sessionManager.isUserRegistered()) {
            navigateToMain();
            return;
        }

        setContentView(R.layout.activity_onboarding);

        etSpecialId = findViewById(R.id.etSpecialId);
        rgRole = findViewById(R.id.rgRole);
        Button btnContinue = findViewById(R.id.btnContinue);

        btnContinue.setOnClickListener(v -> validateAndSave());
    }

    private void validateAndSave() {
        String idInput = etSpecialId.getText().toString().trim();

        if (TextUtils.isEmpty(idInput)) {
            etSpecialId.setError("Identification number is required");
            etSpecialId.requestFocus();
            return;
        }

        // Optional: Enforce a minimum length or specific STI ID format here
        if (idInput.length() < 6) {
            etSpecialId.setError("Please enter a valid identification number");
            etSpecialId.requestFocus();
            return;
        }

        String selectedRole = (rgRole.getCheckedRadioButtonId() == R.id.rbTeacher)
                ? "Teacher"
                : "Student";

        sessionManager.saveUserSession(idInput, selectedRole);
        navigateToMain();
    }

    private void navigateToMain() {
        Intent intent = new Intent(this, MainActivity.class);
        startActivity(intent);
        finish(); // Prevents user from pressing Back to return to onboarding
    }
}