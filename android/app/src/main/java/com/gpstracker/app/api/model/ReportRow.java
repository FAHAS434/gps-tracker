package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

/** Une ligne de rapport : un jour ("date") ou un mois ("month"). */
public class ReportRow {
    /** Jour "2026-11-03" (rapport journalier). */
    public String date;

    /** Mois "2026-11" (rapport mensuel). */
    public String month;

    @SerializedName("distance_km")
    public double distanceKm;

    @SerializedName("driving_minutes")
    public int drivingMinutes;

    @SerializedName("max_speed_kmh")
    public double maxSpeedKmh;

    /** Consommation estimée (null = non réglée). */
    @SerializedName("fuel_liters")
    public Double fuelLiters;

    @SerializedName("fuel_cost_dh")
    public Double fuelCostDh;
}
