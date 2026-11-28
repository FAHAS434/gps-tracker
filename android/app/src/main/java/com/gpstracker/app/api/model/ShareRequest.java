package com.gpstracker.app.api.model;

/** Corps de POST /vehicles/{id}/share : durée du lien en heures (1 à 24). */
public class ShareRequest {
    public final int hours;

    public ShareRequest(int hours) {
        this.hours = hours;
    }
}
