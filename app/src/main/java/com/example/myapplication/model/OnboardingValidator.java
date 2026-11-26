package com.example.myapplication.model;

public class OnboardingValidator {

    public static String validateStudentId(String id) {
        if (id.isEmpty()) {
            return "Student ID is required.";
        }
        // Keep your existing STI student ID regex/length check here
        if (!id.matches("\\d{11}")) {
            return "Enter a valid 11-digit Student ID.";
        }
        return null;
    }

    public static String validateTeacherId(String id) {
        if (id.isEmpty()) {
            return "Employee ID is required.";
        }
        // Adjust regex/format to match STI faculty/employee IDs
        if (!id.matches("[A-Z]{3}\\d{4}")) {
            return "Enter a valid Employee ID.";
        }
        return null;
    }
}