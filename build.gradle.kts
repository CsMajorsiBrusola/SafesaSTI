// Project-level Gradle plugin configuration.
plugins {

    // Android application build plugin.
    alias(libs.plugins.android.application) apply false

    // Google Services plugin for Firebase integration.
    alias(libs.plugins.google.services) apply false
}