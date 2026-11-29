package com.safesasti.app.model;

/**
 * Provides client-side validation for school identification numbers
 * entered during the onboarding process.
 *
 * Validates student and employee identification number formats
 * before submitting verification requests to the backend.
 *
 * This class validates identification formats only and does not
 * verify whether an identification number exists in the school directory.
 */
public class OnboardingValidator {

    /**
     * Validates the format of a student identification number.
     *
     * Requires exactly 11 numeric digits and preserves leading zeros
     * by treating the identification number as a String.
     *
     * @param id Student identification number entered by the user.
     * @return Error message if validation fails, or null if valid.
     */
    public static String validateStudentId(String id) {

        // Reject empty student identification numbers.
        if (id.isEmpty()) {
            return "Student ID is required.";
        }

        // Require exactly 11 numeric digits.
        if (!id.matches("\\d{11}")) {
            return "Enter a valid 11-digit Student ID.";
        }

        return null;
    }

    /**
     * Validates the format of a faculty or employee identification number.
     *
     * Requires three uppercase alphabetic characters followed
     * by exactly four numeric digits.
     *
     * @param id Employee identification number entered by the user.
     * @return Error message if validation fails, or null if valid.
     */
    public static String validateTeacherId(String id) {

        // Reject empty employee identification numbers.
        if (id.isEmpty()) {
            return "Employee ID is required.";
        }

        // Require three uppercase letters followed by four digits.
        if (!id.matches("[A-Z]{3}\\d{4}")) {
            return "Enter a valid Employee ID.";
        }

        return null;
    }
}
