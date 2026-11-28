package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/** Réponse de GET /vehicles/{id}/guard : Mode Garde + journal. */
public class GuardStatus {
    public boolean enabled;
    public String since;
    /** Point de garde (position au moment de l'activation). */
    public Double latitude;
    public Double longitude;

    /** Date du déclenchement (null = pas déclenché depuis l'activation). */
    @SerializedName("triggered_at")
    public String triggeredAt;

    @SerializedName("distance_m")
    public double distanceM;

    @SerializedName("sms_alarm")
    public boolean smsAlarm;

    /** Le serveur sait envoyer les notifications push (Firebase configuré). */
    @SerializedName("push_configured")
    public boolean pushConfigured;

    public boolean simulated;
    public List<Event> events;

    public static class Event {
        public int id;
        /** armed | disarmed | triggered | sms_on | sms_off */
        public String kind;
        /** ignition | movement */
        public String reason;
        public String detail;

        @SerializedName("user_email")
        public String userEmail;

        public Double latitude;
        public Double longitude;

        @SerializedName("speed_kmh")
        public Double speedKmh;

        @SerializedName("distance_m")
        public Double distanceM;

        @SerializedName("created_at")
        public String createdAt;
    }

    /** Le dernier déclenchement du journal (null si aucun). */
    public Event lastTrigger() {
        if (events != null) {
            for (Event e : events) {
                if ("triggered".equals(e.kind)) {
                    return e;
                }
            }
        }
        return null;
    }
}
