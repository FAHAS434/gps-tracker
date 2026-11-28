package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/** Réponse de GET /vehicles/{id}/mileage : jour, semaine, mois vs période précédente. */
public class Mileage {
    @SerializedName("fuel_consumption_l100")
    public Double fuelConsumptionL100;

    @SerializedName("fuel_price_dh")
    public Double fuelPriceDh;

    public List<Period> periods;

    public static class Period {
        /** day | week | month */
        public String period;
        public String start;
        public String end;

        @SerializedName("distance_km")
        public double distanceKm;

        @SerializedName("previous_km")
        public double previousKm;

        @SerializedName("change_km")
        public double changeKm;

        /** null si la période précédente vaut 0 km. */
        @SerializedName("change_percent")
        public Double changePercent;

        @SerializedName("fuel_liters")
        public Double fuelLiters;

        @SerializedName("fuel_cost_dh")
        public Double fuelCostDh;
    }
}
