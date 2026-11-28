package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

/** Un point GPS (position actuelle ou point de l'historique). */
public class Position {
    /** Date ISO 8601, ex. "2026-11-28T10:45:25Z". */
    public String timestamp;
    public double latitude;
    public double longitude;

    @SerializedName("speed_kmh")
    public double speedKmh;

    /** Cap en degrés : 0 = nord, 90 = est. */
    public double course;
    public boolean moving;
}
