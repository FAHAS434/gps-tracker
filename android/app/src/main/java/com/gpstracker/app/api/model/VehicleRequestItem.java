package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

/** Une demande d'ajout de véhicule (réponse de l'API). */
public class VehicleRequestItem {
    public int id;
    public String brand;
    public String model;
    public String plate;

    /** pending (en attente) | done (traitée) */
    public String status;

    @SerializedName("created_at")
    public String createdAt;
}
