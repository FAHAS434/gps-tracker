package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/** Rapport de kilométrage : journalier (days) ou mensuel (months). */
public class MileageReport {
    @SerializedName("vehicle_name")
    public String vehicleName;

    public String plate;
    public boolean simulated;

    @SerializedName("total_km")
    public double totalKm;

    @SerializedName("total_driving_minutes")
    public int totalDrivingMinutes;

    @SerializedName("total_fuel_liters")
    public Double totalFuelLiters;

    @SerializedName("total_fuel_cost_dh")
    public Double totalFuelCostDh;

    /** Rapport journalier d'un mois. */
    public List<ReportRow> days;

    /** Rapport mensuel d'une année. */
    public List<ReportRow> months;
}
