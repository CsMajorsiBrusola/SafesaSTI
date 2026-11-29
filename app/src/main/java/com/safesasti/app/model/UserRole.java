package com.safesasti.app.model;

import android.text.InputFilter;
import android.text.InputType;

import androidx.annotation.IdRes;
import androidx.annotation.Nullable;

import com.safesasti.app.R;

/**
 * Defines the supported institutional roles within the application.
 *
 * Centralizes role-specific input configurations, identification
 * number restrictions, validation messages, and onboarding behavior.
 *
 * Delegates identification number format validation to
 * OnboardingValidator.
 */
public enum UserRole {

    /**
     * Represents students using an 11-digit numeric identification number.
     *
     * Restricts input to a numeric keyboard and a maximum
     * length of 11 characters.
     */
    STUDENT(
            "Student",
            "e.g. 02000123456",
            "Student ID is required.",
            InputType.TYPE_CLASS_NUMBER,
            new InputFilter[]{
                    new InputFilter.LengthFilter(11)
            }
    ),

    /**
     * Represents faculty members using an alphanumeric
     * employee identification number.
     *
     * Configures uppercase text input, disables keyboard suggestions,
     * and restricts input to a maximum length of seven characters.
     */
    TEACHER(
            "Faculty",
            "e.g. ORT1234",
            "Faculty ID is required.",
            InputType.TYPE_CLASS_TEXT
                    | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                    | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
            new InputFilter[]{
                    new InputFilter.AllCaps(),
                    new InputFilter.LengthFilter(7)
            }
    );

    // Institutional role label used by the UI and authentication backend.
    public final String label;

    // Example identification number displayed in the input field.
    public final String hint;

    // Validation message displayed when the input field is empty.
    public final String emptyError;

    // Android input type configuration for the identification field.
    public final int inputType;

    // Input filters controlling character capitalization and maximum length.
    public final InputFilter[] filters;

    /**
     * Initializes a user role with its corresponding
     * onboarding input configuration.
     *
     * @param label Institutional role label.
     * @param hint Example identification number.
     * @param emptyError Error message for empty input.
     * @param inputType Android input type configuration.
     * @param filters Input restrictions applied to the identification field.
     */
    UserRole(
            String label,
            String hint,
            String emptyError,
            int inputType,
            InputFilter[] filters
    ) {

        this.label = label;
        this.hint = hint;
        this.emptyError = emptyError;
        this.inputType = inputType;
        this.filters = filters;
    }

    /**
     * Determines the selected user role based on the
     * checked radio button resource identifier.
     *
     * @param checkedId Resource ID of the selected radio button.
     * @return Corresponding UserRole, or null if no recognized
     *         role is selected.
     */
    @Nullable
    public static UserRole fromRadioId(@IdRes int checkedId) {

        if (checkedId == R.id.rbTeacher) {
            return TEACHER;
        }

        if (checkedId == R.id.rbStudent) {
            return STUDENT;
        }

        return null;
    }

    /**
     * Validates an identification number according to
     * the selected institutional role.
     *
     * Checks for empty input before delegating format validation
     * to the appropriate OnboardingValidator method.
     *
     * This method validates identification formats only and does
     * not verify the user's existence in the school directory.
     *
     * @param idInput Identification number entered by the user.
     * @return Error message if validation fails, or null if valid.
     */
    @Nullable
    public String validate(String idInput) {

        // Return the role-specific error message for empty input.
        if (idInput.isEmpty()) {
            return emptyError;
        }

        // Delegate format validation according to the selected role.
        return (this == TEACHER)
                ? OnboardingValidator.validateTeacherId(idInput)
                : OnboardingValidator.validateStudentId(idInput);
    }
}
