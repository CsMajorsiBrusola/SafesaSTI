package com.safesasti.app.model;

import com.google.firebase.firestore.FieldValue;

import java.util.HashMap;
import java.util.Map;

public class EmergencyReport {

    private final String reporterUid;
    private final String identificationNumber;
    private final String fullName;
    private final String role;
    private final SOSMode emergencyType;

    public EmergencyReport(
            String reporterUid,
            String identificationNumber,
            String fullName,
            String role,
            SOSMode emergencyType) {

        this.reporterUid = reporterUid;
        this.identificationNumber = identificationNumber;
        this.fullName = fullName;
        this.role = role;
        this.emergencyType = emergencyType;
    }

    public Map<String, Object> toMap() {

        Map<String, Object> report = new HashMap<>();

        report.put("reporterUid", reporterUid);
        report.put("identificationNumber", identificationNumber);
        report.put("fullName", fullName);
        report.put("role", role);
        report.put("emergencyType", emergencyType.name());

        // Initial report status
        report.put("status", "pending");

        // Firebase server-generated timestamp
        report.put("createdAt", FieldValue.serverTimestamp());

        // Temporary until audio transmission is implemented
        report.put("audioUrl", null);

        // Development reports only
        report.put("isTest", true);

        return report;
    }
}