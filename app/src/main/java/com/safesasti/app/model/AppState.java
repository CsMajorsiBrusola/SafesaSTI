package com.safesasti.app.model;

/**
 * Defines the operational states of the emergency reporting interface.
 *
 * Used by MainActivity to manage UI transitions, control user
 * interactions, and prevent conflicting emergency reporting operations.
 */
public enum AppState {

    /**
     * Default application state, waiting for the user
     * to initiate an emergency report.
     */
    IDLE,

    /**
     * An emergency category has been selected and the user
     * is preparing or recording a voice message.
     */
    REPORTING,

    /**
     * An emergency report and its associated audio recording
     * are being submitted to Firebase Firestore.
     *
     * Prevents duplicate submissions while the operation is pending.
     */
    SUBMITTING,

    /**
     * The emergency report has been successfully submitted
     * and the confirmation dialog is being displayed.
     *
     * The application returns to IDLE after dialog dismissal.
     */
    CONFIRMATION
}
