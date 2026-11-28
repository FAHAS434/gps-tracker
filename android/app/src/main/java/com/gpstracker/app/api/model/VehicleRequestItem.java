package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

/** Une demande d'ajout de véhicule (réponse de l'API). */
public class VehicleRequestItem {
    public int id;

    @SerializedName("user_id")
    public int userId;

    @SerializedName("user_name")
    public String userName;

    @SerializedName("user_email")
    public String userEmail;

    public String brand;
    public String model;
    public String plate;

    /** pending (en attente) | done (traitée) */
    public String status;

    @SerializedName("created_at")
    public String createdAt;
}
