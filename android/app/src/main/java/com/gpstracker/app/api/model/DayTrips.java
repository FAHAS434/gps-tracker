package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/** Réponse de GET /vehicles/{id}/trips?date= : résumé du jour + trajets. */
public class DayTrips {
    public String date;
    public Summary summary;
    public List<Trip> trips;

    public static class Summary {
        @SerializedName("distance_km")
        public double distanceKm;

        @SerializedName("driving_minutes")
        public int drivingMinutes;

        @SerializedName("max_speed_kmh")
        public double maxSpeedKmh;

        public int stops;
        public int trips;
    }

    public static class Trip {
        public Place start;
        public Place end;

        @SerializedName("distance_km")
        public double distanceKm;

        @SerializedName("duration_minutes")
        public int durationMinutes;

        @SerializedName("max_speed_kmh")
        public double maxSpeedKmh;

        public boolean ongoing;
    }

    public static class Place {
        public double latitude;
        public double longitude;
        /** null = adresse pas (encore) connue. */
        public String address;
        public String time;
    }
}
