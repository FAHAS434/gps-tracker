package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

/** Corps de POST /vehicles (création) et PATCH /vehicles/{id} (modification). */
public class VehicleSaveRequest {
    public final String name;
    public final String brand;
    public final String model;
    public final String plate;
    public final String imei;

    @SerializedName("user_id")
    public final int userId;

    @SerializedName("speed_limit_kmh")
    public final Integer speedLimitKmh;

    /** null = champ non envoyé (inchangé). */
    @SerializedName("supports_listen")
    public final Boolean supportsListen;

    public VehicleSaveRequest(String name, String brand, String model, String plate, String imei, int userId,
                              Integer speedLimitKmh) {
        this(name, brand, model, plate, imei, userId, speedLimitKmh, null);
    }

    public VehicleSaveRequest(String name, String brand, String model, String plate, String imei, int userId,
                              Integer speedLimitKmh, Boolean supportsListen) {
        this.supportsListen = supportsListen;
        this.name = name;
        this.brand = brand;
        this.model = model;
        this.plate = plate;
        this.imei = imei;
        this.userId = userId;
        this.speedLimitKmh = speedLimitKmh;
    }
}
