package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

/** Réponse de GET /vehicles/{id}/status : panneaux "Maintenant" et "Boîtier". */
public class VehicleStatus {
    public String timestamp;
    public double latitude;
    public double longitude;
    /** Adresse (null si inconnue). */
    public String address;

    @SerializedName("speed_kmh")
    public double speedKmh;

    public double course;
    public boolean moving;
    /** Contact allumé (null si le traceur ne le fournit pas). */
    public Boolean ignition;

    @SerializedName("stopped_since")
    public String stoppedSince;

    @SerializedName("stopped_more_than_24h")
    public boolean stoppedMoreThan24h;

    public boolean simulated;
    public DeviceInfo device;

    /** Panneau "Boîtier" : null = le traceur ne fournit pas la valeur. */
    public static class DeviceInfo {
        public Boolean online;

        @SerializedName("last_communication")
        public String lastCommunication;

        @SerializedName("external_voltage")
        public Double externalVoltage;

        @SerializedName("battery_voltage")
        public Double batteryVoltage;

        @SerializedName("battery_level")
        public Integer batteryLevel;

        public Integer satellites;

        @SerializedName("gsm_signal")
        public Integer gsmSignal;
    }
}
