package com.safesasti.app.config;

/**
 * Centralizes backend configuration values used by the application.
 *
 * Provides the Google Apps Script web application endpoint
 * responsible for school identity verification and OTP operations.
 *
 * This utility class cannot be instantiated or extended.
 */
public final class BackendConfig {

    /**
     * Google Apps Script web application endpoint used
     * for backend API requests.
     */
    public static final String API_URL =
            "https://script.google.com/macros/s/AKfycbz7HG3i8iZsAFKd6PDl8V9OvavmiScnoMQ6fn2Pm3bl9jDtCQt4lEFOLpb9BC1ftZTDsA/exec";

    /**
     * Prevents instantiation of this configuration utility class.
     */
    private BackendConfig() {
        // Configuration values are accessed statically.
    }
}
