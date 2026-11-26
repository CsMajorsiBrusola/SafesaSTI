package com.example.myapplication.model;

import android.graphics.Color;

public enum SOSMode {
    MEDICAL("#59501C", "◄ Release for Medical SOS"),
    SECURITY("#1C455E", "Release for Security SOS ►"),
    FIRERESCUE("#1E5426", "▲ Release for Fire & Rescue SOS");

    public final int previewBgColor;
    public final String previewHeaderHint;

    SOSMode(String previewHex, String previewHeaderHint) {
        this.previewBgColor = Color.parseColor(previewHex);
        this.previewHeaderHint = previewHeaderHint;
    }
}