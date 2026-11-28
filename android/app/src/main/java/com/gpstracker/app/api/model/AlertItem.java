package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

/** Une alerte renvoyée par GET /alerts. */
public class AlertItem {
    public int id;

    @SerializedName("vehicle_id")
    public int vehicleId;

    @SerializedName("vehicle_name")
    public String vehicleName;

    /** ignition_on | overspeed | power_cut | geofence_enter | geofence_exit */
    public String type;

    /** Texte français du serveur (utilisé si le type est inconnu de l'app). */
    public String message;

    /** Date ISO 8601 du point GPS qui a déclenché l'alerte. */
    @SerializedName("occurred_at")
    public String occurredAt;

    public Double latitude;
    public Double longitude;

    @SerializedName("speed_kmh")
    public Double speedKmh;

    @SerializedName("limit_kmh")
    public Integer limitKmh;

    @SerializedName("zone_name")
    public String zoneName;

    public boolean read;
}
