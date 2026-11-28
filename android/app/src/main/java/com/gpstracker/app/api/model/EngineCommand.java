package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

/** Une commande moteur du journal. */
public class EngineCommand {
    public int id;

    /** stop | resume */
    public String command;

    /** simulated | sent | refused | failed */
    public String status;

    public String detail;

    @SerializedName("user_email")
    public String userEmail;

    @SerializedName("speed_kmh")
    public Double speedKmh;

    @SerializedName("created_at")
    public String createdAt;
}
