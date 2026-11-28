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

    /** Marque / modèle (facultatifs). */
    public String brand;
    public String model;

    /** Limite de vitesse pour l'alerte de survitesse (null = pas d'alerte). */
    @SerializedName("speed_limit_kmh")
    public Integer speedLimitKmh;

    /** Le boîtier sait faire l'écoute à distance (réglé par l'admin). */
    @SerializedName("supports_listen")
    public boolean supportsListen;

    /** Consommation estimée (L/100 km) et prix du litre en DH (null = non réglés). */
    @SerializedName("fuel_consumption_l100")
    public Double fuelConsumptionL100;

    @SerializedName("fuel_price_dh")
    public Double fuelPriceDh;
}
