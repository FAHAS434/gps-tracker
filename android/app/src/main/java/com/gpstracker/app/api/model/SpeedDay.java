package com.gpstracker.app.api.model;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/** Réponse de GET /vehicles/{id}/speed?date= : courbe, vitesse max, dépassements. */
public class SpeedDay {
    public String date;

    /** null = pas de limite réglée. */
    @SerializedName("speed_limit_kmh")
    public Integer speedLimitKmh;

    @SerializedName("max_speed_kmh")
    public double maxSpeedKmh;

    @SerializedName("max_speed_at")
    public String maxSpeedAt;

    public List<Point> points;
    public List<Overspeed> overspeeds;

    public static class Point {
        public String time;

        @SerializedName("speed_kmh")
        public double speedKmh;
    }

    public static class Overspeed {
        public String start;
        public String end;

        @SerializedName("max_speed_kmh")
        public double maxSpeedKmh;

        @SerializedName("duration_minutes")
        public int durationMinutes;
    }
}
