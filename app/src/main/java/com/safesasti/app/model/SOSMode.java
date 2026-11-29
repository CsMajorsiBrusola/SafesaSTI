package com.safesasti.app.model;

import android.graphics.Color;

/**
 * Defines the supported emergency categories within the application.
 *
 * Each emergency category contains a corresponding background color
 * and header message used to provide visual feedback while the
 * user selects an SOS category through the radial drag interface.
 *
 * Enum names are also used to identify emergency categories
 * when submitting reports to Firebase Firestore.
 */
public enum SOSMode {

    /**
     * Represents medical emergencies requiring medical assistance.
     */
    MEDICAL("#59501C", "Release for Medical SOS"),

    /**
     * Represents security emergencies requiring security assistance.
     */
    SECURITY("#1C455E", "Release for Security SOS"),

    /**
     * Represents fire and rescue emergencies requiring
     * fire suppression or rescue assistance.
     */
    FIRERESCUE("#1E5426", "Release for Fire & Rescue SOS");

    // Background color displayed while previewing an emergency category.
    public final int previewBgColor;

    // Header message displayed while previewing an emergency category.
    public final String previewHeaderHint;

    /**
     * Initializes an emergency category with its corresponding
     * preview background color and header message.
     *
     * Converts the hexadecimal color string into an Android-compatible
     * integer color value for use by the user interface.
     *
     * @param previewHex Hexadecimal background color.
     * @param previewHeaderHint Header message displayed during selection.
     */
    SOSMode(String previewHex, String previewHeaderHint) {

        this.previewBgColor = Color.parseColor(previewHex);
        this.previewHeaderHint = previewHeaderHint;
    }
}
