package com.gpstracker.app.api.model;

/** Corps de POST /vehicle-requests : demande d'ajout de véhicule. */
public class VehicleRequestCreate {
    public final String brand;
    public final String model;
    public final String plate;

    public VehicleRequestCreate(String brand, String model, String plate) {
        this.brand = brand;
        this.model = model;
        this.plate = plate;
    }
}
