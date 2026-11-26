package com.example.myapplication.ui;

import android.widget.EditText;
import android.widget.RadioGroup;

import androidx.annotation.Nullable;

import com.example.myapplication.model.UserRole;

public class OnboardingFormController {

    private final EditText etSpecialId;
    private final RadioGroup rgRole;

    public OnboardingFormController(EditText etSpecialId, RadioGroup rgRole) {
        this.etSpecialId = etSpecialId;
        this.rgRole = rgRole;

        applyRoleRules(getSelectedRole());
        rgRole.setOnCheckedChangeListener((group, checkedId) -> {
            etSpecialId.setText("");
            applyRoleRules(UserRole.fromRadioId(checkedId));
        });
    }

    @Nullable
    public UserRole getSelectedRole() {
        return UserRole.fromRadioId(rgRole.getCheckedRadioButtonId());
    }

    public String getIdInput() {
        return etSpecialId.getText().toString().trim();
    }

    public void showInputError(String message) {
        etSpecialId.setError(message);
        etSpecialId.requestFocus();
    }

    public void focusEndOfInput() {
        etSpecialId.requestFocus();
        etSpecialId.setSelection(etSpecialId.getText().length());
    }

    private void applyRoleRules(@Nullable UserRole role) {
        etSpecialId.setError(null);
        UserRole target = (role != null) ? role : UserRole.STUDENT;
        etSpecialId.setHint(target.hint);
        etSpecialId.setInputType(target.inputType);
        etSpecialId.setFilters(target.filters);
    }
}