package com.gpstracker.app.api.model;

/** Jeton Firebase du téléphone (POST /devices, /devices/unregister). */
public class DeviceTokenRequest {
    public final String token;

    public DeviceTokenRequest(String token) {
        this.token = token;
    }
}
