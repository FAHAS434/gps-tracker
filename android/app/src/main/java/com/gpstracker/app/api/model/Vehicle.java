package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

/** Un véhicule renvoyé par GET /vehicles. */
public class Vehicle {
    public int id;
    public String name;
    public String plate;
    public String imei;

    @SerializedName("user_id")
    public int userId;
}
