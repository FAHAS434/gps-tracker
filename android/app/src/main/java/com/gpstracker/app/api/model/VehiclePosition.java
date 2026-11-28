package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

/** Réponse de GET /vehicles/{id}/position. */
public class VehiclePosition extends Position {
    @SerializedName("vehicle_id")
    public int vehicleId;

    /** true = position simulée (backend en mode SIMULATION). */
    public boolean simulated;
}
