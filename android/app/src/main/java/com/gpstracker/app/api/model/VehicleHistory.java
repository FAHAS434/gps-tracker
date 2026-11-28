package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/** Réponse de GET /vehicles/{id}/history?date=YYYY-MM-DD. */
public class VehicleHistory {
    @SerializedName("vehicle_id")
    public int vehicleId;

    public String date;
    public boolean simulated;
    public int count;
    public List<Position> positions;
}
