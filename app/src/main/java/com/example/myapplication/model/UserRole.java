package com.example.myapplication.model;

import android.text.InputFilter;
import android.text.InputType;

import androidx.annotation.IdRes;
import androidx.annotation.Nullable;

import com.example.myapplication.R;

public enum UserRole {
    STUDENT(
            "Student",
            "e.g. 02000123456",
            "Student ID is required.",
            InputType.TYPE_CLASS_NUMBER,
            new InputFilter[]{ new InputFilter.LengthFilter(11) }
    ),
    TEACHER(
            "Teacher",
            "e.g., ORT1234",
            "Faculty ID is required.",
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
            new InputFilter[]{ new InputFilter.AllCaps(), new InputFilter.LengthFilter(7) }
    );

    public final String label;
    public final String hint;
    public final String emptyError;
    public final int inputType;
    public final InputFilter[] filters;

    UserRole(String label, String hint, String emptyError, int inputType, InputFilter[] filters) {
        this.label = label;
        this.hint = hint;
        this.emptyError = emptyError;
        this.inputType = inputType;
        this.filters = filters;
    }

    @Nullable
    public static UserRole fromRadioId(@IdRes int checkedId) {
        if (checkedId == R.id.rbTeacher) return TEACHER;
        if (checkedId == R.id.rbStudent) return STUDENT;
        return null;
    }

    @Nullable
    public String validate(String idInput) {
        if (idInput.isEmpty()) return emptyError;
        return (this == TEACHER)
                ? OnboardingValidator.validateTeacherId(idInput)
                : OnboardingValidator.validateStudentId(idInput);
    }
}