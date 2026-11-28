package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

/** Zone ronde (géofencing) d'un véhicule. */
public class Zone {
    public int id;

    @SerializedName("vehicle_id")
    public int vehicleId;

    public String name;
    public double latitude;
    public double longitude;

    @SerializedName("radius_m")
    public int radiusM;

    @SerializedName("alert_on_enter")
    public boolean alertOnEnter;

    @SerializedName("alert_on_exit")
    public boolean alertOnExit;

    /** Le véhicule est-il dans la zone ? (null = pas encore évalué) */
    public Boolean inside;
}
