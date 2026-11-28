package com.gpstracker.app.api.model;

/** Corps de POST /vehicles/{id}/listen. */
public class ListenRequest {
    /** Case "J'accepte les conditions" (obligatoire à la 1re utilisation). */
    public final boolean consent;
    /** Numéro à rappeler (null = celui du compte). */
    public final String phone;

    public ListenRequest(boolean consent, String phone) {
        this.consent = consent;
        this.phone = phone;
    }
}
