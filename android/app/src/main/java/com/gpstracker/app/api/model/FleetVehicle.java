package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

/** Un véhicule de la carte de la flotte (GET /fleet/positions). */
public class FleetVehicle {
    @SerializedName("vehicle_id")
    public int vehicleId;

    public String name;
    public String plate;
    public String imei;

    @SerializedName("owner_name")
    public String ownerName;

    /** online | stale | no_position | unknown_device | error */
    public String status;
    public String detail;

    public Double latitude;
    public Double longitude;

    @SerializedName("speed_kmh")
    public Double speedKmh;

    public Boolean moving;
    public String timestamp;

    @SerializedName("minutes_ago")
    public Integer minutesAgo;
}
