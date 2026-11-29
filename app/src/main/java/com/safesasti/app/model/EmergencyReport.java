package com.safesasti.app.model;

import com.google.firebase.firestore.FieldValue;

import java.util.HashMap;
import java.util.Map;

/**
 * Represents the metadata of an emergency report submitted by
 * an authenticated and verified user.
 *
 * Contains reporter information, emergency category, and a reference
 * to the corresponding audio document.
 *
 * Converts report information into a Firestore-compatible map
 * for database submission.
 */
public class EmergencyReport {

    // Verified reporter identity and account information.
    private final String reporterUid;
    private final String identificationNumber;
    private final String fullName;
    private final String role;

    // Selected emergency category.
    private final SOSMode emergencyType;

    // Identifier of the corresponding audio document in Firestore.
    private final String audioDocumentId;

    /**
     * Initializes an emergency report using verified reporter
     * information and the selected emergency category.
     *
     * @param reporterUid Firebase UID of the authenticated reporter.
     * @param identificationNumber Official STI identification number.
     * @param fullName Verified full name of the reporter.
     * @param role Verified institutional role of the reporter.
     * @param emergencyType Selected emergency category.
     * @param audioDocumentId Identifier of the corresponding audio document.
     */
    public EmergencyReport(
            String reporterUid,
            String identificationNumber,
            String fullName,
            String role,
            SOSMode emergencyType,
            String audioDocumentId) {

        this.reporterUid = reporterUid;
        this.identificationNumber = identificationNumber;
        this.fullName = fullName;
        this.role = role;
        this.emergencyType = emergencyType;
        this.audioDocumentId = audioDocumentId;
    }

    /**
     * Converts emergency report metadata into a key-value map
     * compatible with Firebase Firestore.
     *
     * Assigns the initial report status, requests a server-generated
     * timestamp, and includes the identifier of the associated audio
     * document.
     *
     * Reports are currently marked as test reports during development.
     *
     * @return Map containing the emergency report document fields.
     */
    public Map<String, Object> toMap() {

        Map<String, Object> report = new HashMap<>();

        // Store verified reporter identity and account information.
        report.put("reporterUid", reporterUid);
        report.put("identificationNumber", identificationNumber);
        report.put("fullName", fullName);
        report.put("role", role);

        // Store the emergency category using its enum name.
        report.put("emergencyType", emergencyType.name());

        // Newly submitted reports are initially pending.
        report.put("status", "pending");

        // Use the Firestore server timestamp instead of the device clock.
        report.put("createdAt", FieldValue.serverTimestamp());

        // Link the report to its corresponding audio document.
        report.put("audioDocumentId", audioDocumentId);

        // Retain test mode until live emergency dispatch is implemented.
        report.put("isTest", true);

        return report;
    }
}
