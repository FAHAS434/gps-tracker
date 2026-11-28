package com.gpstracker.app.api.model;

/** Corps de POST /vehicles/{id}/guard et /guard/sms-alarm. */
public class GuardSwitch {
    public final boolean enabled;

    public GuardSwitch(boolean enabled) {
        this.enabled = enabled;
    }
}
