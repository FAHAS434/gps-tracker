package com.gpstracker.app.util;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/**
 * Calculs et mises en forme NEUTRES (sans texte français ou arabe).
 * Les textes ("il y a 5 min", "km/h"...) sont dans les ressources strings.xml,
 * pour être traduits. Classe Java pure (sans Android) : testable avec JUnit.
 */
public final class PositionFormatter {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    private PositionFormatter() {
    }

    /** "2026-11-28T10:45:25Z" -> "10:45" (heure du fuseau donné). Renvoie "--:--" si invalide. */
    public static String time(String isoTimestamp, ZoneId zone) {
        OffsetDateTime t = parse(isoTimestamp);
        return t == null ? "--:--" : t.atZoneSameInstant(zone).format(TIME);
    }

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.ROOT);

    /** "2026-11-28T10:45:25Z" -> "28/11 10:45" (fuseau donné). Renvoie "" si invalide. */
    public static String dateTime(String isoTimestamp, ZoneId zone) {
        OffsetDateTime t = parse(isoTimestamp);
        return t == null ? "" : t.atZoneSameInstant(zone).format(DATE_TIME);
    }

    /** Vitesse arrondie, jamais négative : 42.6 -> 43. */
    public static long speedRounded(double speedKmh) {
        return Math.round(Math.max(0, speedKmh));
    }

    /** Minutes écoulées depuis la position (0 si dans le futur), ou -1 si date invalide. */
    public static long minutesAgo(String isoTimestamp, OffsetDateTime now) {
        OffsetDateTime t = parse(isoTimestamp);
        if (t == null) {
            return -1;
        }
        return Math.max(0, Duration.between(t, now).toMinutes());
    }

    /** Distance totale (km) d'une suite de points [lat, lon] (formule de haversine). */
    public static double distanceKm(double[][] points) {
        double total = 0;
        for (int i = 1; i < points.length; i++) {
            total += haversineKm(points[i - 1][0], points[i - 1][1], points[i][0], points[i][1]);
        }
        return total;
    }

    /** 12.345 -> "12,3" (fr) ou "12.3" (en) : une décimale, séparateur de la langue. */
    public static String oneDecimal(double value, Locale locale) {
        return String.format(locale, "%.1f", value);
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
