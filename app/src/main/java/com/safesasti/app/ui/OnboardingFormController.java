package com.safesasti.app.ui;

import android.widget.EditText;
import android.widget.RadioGroup;

import androidx.annotation.Nullable;

import com.safesasti.app.model.UserRole;

/**
 * Manages user input and role selection within the onboarding form.
 *
 * Responsible for applying role-specific input configurations,
 * retrieving entered identification numbers, displaying validation
 * errors, and managing input field focus.
 *
 * Delegates role-specific configurations to the UserRole enum.
 */
public class OnboardingFormController {

    // Input field for the user's school identification number.
    private final EditText etSpecialId;

    // Radio group used to select the user's institutional role.
    private final RadioGroup rgRole;

    /**
     * Initializes the onboarding form controller and registers
     * a listener for role selection changes.
     *
     * Applies the initial role configuration and clears the
     * identification field whenever the selected role changes
     * to prevent incompatible identification formats.
     *
     * @param etSpecialId Identification number input field.
     * @param rgRole Radio group containing the available user roles.
     */
    public OnboardingFormController(
            EditText etSpecialId,
            RadioGroup rgRole
    ) {

        this.etSpecialId = etSpecialId;
        this.rgRole = rgRole;

        // Apply the configuration of the initially selected role.
        applyRoleRules(getSelectedRole());

        // Reset the identification field and update its restrictions
        // whenever the user selects a different role.
        rgRole.setOnCheckedChangeListener((group, checkedId) -> {
            etSpecialId.setText("");
            applyRoleRules(UserRole.fromRadioId(checkedId));
        });
    }

    /**
     * Retrieves the currently selected institutional role.
     *
     * Converts the selected radio button resource ID into
     * its corresponding UserRole enum constant.
     *
     * @return Selected UserRole, or null if no recognized
     *         role is selected.
     */
    @Nullable
    public UserRole getSelectedRole() {

        return UserRole.fromRadioId(
                rgRole.getCheckedRadioButtonId()
        );
    }

    /**
     * Retrieves the identification number entered by the user.
     *
     * Removes leading and trailing whitespace while preserving
     * the identification number as a String, including leading zeros.
     *
     * @return Trimmed identification number.
     */
    public String getIdInput() {

        return etSpecialId.getText().toString().trim();
    }

    /**
     * Displays a validation error on the identification input field
     * and directs focus to the field for correction.
     *
     * @param message Validation error message to display.
     */
    public void showInputError(String message) {

        etSpecialId.setError(message);
        etSpecialId.requestFocus();
    }

    /**
     * Directs focus to the identification input field and
     * positions the cursor at the end of its current content.
     *
     * Allows the user to conveniently edit their existing
     * identification number without clearing the field.
     */
    public void focusEndOfInput() {

        etSpecialId.requestFocus();
        etSpecialId.setSelection(
                etSpecialId.getText().length()
        );
    }

    /**
     * Applies the input configuration associated with
     * the selected institutional role.
     *
     * Updates the input hint, keyboard type, capitalization
     * rules, and maximum input length.
     *
     * Defaults to the student input configuration when
     * no recognized role is selected.
     *
     * @param role Selected institutional role, or null if unavailable.
     */
    private void applyRoleRules(@Nullable UserRole role) {

        // Clear validation errors associated with the previous role.
        etSpecialId.setError(null);

        // Use student input restrictions as the default configuration.
        UserRole target = (role != null)
                ? role
                : UserRole.STUDENT;

        // Apply the selected role's input configuration.
        etSpecialId.setHint(target.hint);
        etSpecialId.setInputType(target.inputType);
        etSpecialId.setFilters(target.filters);
    }
}
