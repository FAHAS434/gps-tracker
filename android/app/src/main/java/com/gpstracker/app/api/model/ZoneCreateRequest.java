package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

/** Corps de POST /vehicles/{id}/zones (alertes d'entrée et de sortie activées par défaut). */
public class ZoneCreateRequest {
    public final String name;
    public final double latitude;
    public final double longitude;

    @SerializedName("radius_m")
    public final int radiusM;

    public ZoneCreateRequest(String name, double latitude, double longitude, int radiusM) {
        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
        this.radiusM = radiusM;
    }
}
