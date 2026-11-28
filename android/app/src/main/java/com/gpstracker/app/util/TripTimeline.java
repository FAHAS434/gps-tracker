package com.gpstracker.app.util;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * Outils de l'écran véhicule : points d'un trajet, relecture.
 * Classe Java pure : testable avec JUnit.
 */
public final class TripTimeline {

    private TripTimeline() {
    }

    /**
     * Indices [début, fin] (inclus) des points dont l'heure est entre start et end.
     * Les heures sont comparées en instants (formats "Z" ou "+01:00" acceptés).
     * Renvoie null si aucun point.
     */
    public static int[] range(List<String> timestamps, String start, String end) {
        Instant from = parse(start);
        Instant to = parse(end);
        if (from == null || to == null) {
            return null;
        }
        int first = -1;
        int last = -1;
        for (int i = 0; i < timestamps.size(); i++) {
            Instant t = parse(timestamps.get(i));
            if (t != null && !t.isBefore(from) && !t.isAfter(to)) {
                if (first < 0) {
                    first = i;
                }
                last = i;
            }
        }
        return first < 0 ? null : new int[]{first, last};
    }

    /**
     * Nombre de points avancés à chaque "image" de la relecture : une relecture
     * dure au plus ~maxFrames images, quelle que soit la longueur du trajet.
     */
    public static int step(int pointCount, int maxFrames) {
        return Math.max(1, (int) Math.ceil(pointCount / (double) Math.max(1, maxFrames)));
    }

    /** Minutes entre deux dates ISO (0 si invalide ou négatif). */
    public static long minutesBetween(String fromIso, String toIso) {
        Instant from = parse(fromIso);
        Instant to = parse(toIso);
        if (from == null || to == null) {
            return 0;
        }
        return Math.max(0, (to.toEpochMilli() - from.toEpochMilli()) / 60000);
    }

    /** true si a est strictement après b (false si une date est invalide). */
    public static boolean isAfter(String a, String b) {
        Instant ia = parse(a);
        Instant ib = parse(b);
        return ia != null && ib != null && ia.isAfter(ib);
    }

    /** Jour local "YYYY-MM-DD" d'une date ISO dans le fuseau donné ("" si invalide). */
    public static String localDate(String iso, java.time.ZoneId zone) {
        Instant t = parse(iso);
        return t == null ? "" : t.atZone(zone).toLocalDate().toString();
    }

    /** "12.62" -> "12,6 V" (une décimale, virgule française). */
    public static String volts(double value) {
        return String.format(java.util.Locale.FRANCE, "%.1f V", value);
    }

    /** Barres de signal GSM : 3 -> "▮▮▮▯▯". */
    public static String bars(int value) {
        int v = Math.max(0, Math.min(5, value));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5; i++) {
            sb.append(i < v ? '▮' : '▯');
        }
        return sb.toString();
    }

    static Instant parse(String iso) {
        if (iso == null) {
            return null;
        }
        try {
            return OffsetDateTime.parse(iso).toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
