package com.gpstracker.app.util;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/**
 * Mise en forme des positions pour l'affichage.
 * Classe Java pure (sans Android) : testable avec JUnit.
 */
public final class PositionFormatter {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE);

    private PositionFormatter() {
    }

    /** "2026-11-28T10:45:25Z" -> "10:45" (heure du fuseau donné). Renvoie "--:--" si invalide. */
    public static String time(String isoTimestamp, ZoneId zone) {
        OffsetDateTime t = parse(isoTimestamp);
        return t == null ? "--:--" : t.atZoneSameInstant(zone).format(TIME);
    }

    /** 42.36 -> "42 km/h". */
    public static String speed(double speedKmh) {
        return Math.round(Math.max(0, speedKmh)) + " km/h";
    }

    /** "à l'instant", "il y a 5 min", "il y a 2 h", "il y a 3 j". */
    public static String ago(String isoTimestamp, OffsetDateTime now) {
        OffsetDateTime t = parse(isoTimestamp);
        if (t == null) {
            return "";
        }
        long minutes = Duration.between(t, now).toMinutes();
        if (minutes < 1) {
            return "à l'instant";
        }
        if (minutes < 60) {
            return "il y a " + minutes + " min";
        }
        if (minutes < 24 * 60) {
            return "il y a " + (minutes / 60) + " h";
        }
        return "il y a " + (minutes / (24 * 60)) + " j";
    }

    /** Distance totale (km) d'une suite de points [lat, lon] (formule de haversine). */
    public static double distanceKm(double[][] points) {
        double total = 0;
        for (int i = 1; i < points.length; i++) {
            total += haversineKm(points[i - 1][0], points[i - 1][1], points[i][0], points[i][1]);
        }
        return total;
    }

    /** 12.345 -> "12,3 km". */
    public static String distance(double km) {
        return String.format(Locale.FRANCE, "%.1f km", km);
    }

    static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * r * Math.asin(Math.sqrt(a));
    }

    private static OffsetDateTime parse(String iso) {
        if (iso == null) {
            return null;
        }
        try {
            return OffsetDateTime.parse(iso);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
