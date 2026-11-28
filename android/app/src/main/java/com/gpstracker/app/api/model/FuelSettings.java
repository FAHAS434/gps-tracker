package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

/** Corps de PUT /vehicles/{id}/fuel (null = effacer). */
public class FuelSettings {
    @SerializedName("fuel_consumption_l100")
    public final Double consumptionL100;

    @SerializedName("fuel_price_dh")
    public final Double priceDh;

    public FuelSettings(Double consumptionL100, Double priceDh) {
        this.consumptionL100 = consumptionL100;
        this.priceDh = priceDh;
    }
}
