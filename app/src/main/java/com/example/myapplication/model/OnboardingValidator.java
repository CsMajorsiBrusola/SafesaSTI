package com.example.myapplication.model;

import android.text.TextUtils;

public class OnboardingValidator {

    private static final int REQUIRED_ID_LENGTH = 10;

    public static String validateId(String rawInput) {
        if (TextUtils.isEmpty(rawInput)) {
            return "Identification number is required";
        }

        String trimmed = rawInput.trim();
        if (!trimmed.matches("\\d{" + REQUIRED_ID_LENGTH + "}")) {
            return "Please enter a valid 9-digit identification number";
        }

        return null; // Valid
    }
}