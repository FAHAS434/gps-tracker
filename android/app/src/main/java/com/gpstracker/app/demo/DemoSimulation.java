package com.gpstracker.app.demo;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Positions simulées autour de Casablanca pour le MODE DÉMO (sans serveur).
 * Même principe que la simulation du backend : garé la nuit au "domicile",
 * trajets et arrêts en journée, retour le soir. Déterministe : même véhicule
 * + même jour = mêmes points. Classe Java pure : testable avec JUnit.
 */
public final class DemoSimulation {

    public static final int STEP_MINUTES = 2;
    public static final int POINTS_PER_DAY = 24 * 60 / STEP_MINUTES; // 720

    // Zone terrestre de Casablanca (évite l'océan)
    static final double LAT_MIN = 33.48, LAT_MAX = 33.585;
    static final double LON_MIN = -7.70, LON_MAX = -7.48;
    private static final double[] CENTER = {(LAT_MIN + LAT_MAX) / 2, (LON_MIN + LON_MAX) / 2};
    private static final double KM_PER_DEG_LAT = 111.32;

    /** Un point GPS simulé. */
    public static final class Point {
        public final ZonedDateTime time;
        public final double latitude;
        public final double longitude;
        public final double speedKmh;
        public final double course;
        public final boolean moving;

        Point(ZonedDateTime time, double latitude, double longitude, double speedKmh, double course) {
            this.time = time;
            this.latitude = latitude;
            this.longitude = longitude;
            this.speedKmh = speedKmh;
            this.course = course;
            this.moving = speedKmh > 0;
        }
    }

    private DemoSimulation() {
    }

    static long seed(String text) {
        long h = 1125899906842597L;
        for (int i = 0; i < text.length(); i++) {
            h = 31 * h + text.charAt(i);
        }
        return h;
    }

    /** "Domicile" du véhicule (garé la nuit). */
    public static double[] home(String imei) {
        Random r = new Random(seed("home:" + imei));
        return new double[]{
                LAT_MIN + 0.01 + r.nextDouble() * (LAT_MAX - LAT_MIN - 0.02),
                LON_MIN + 0.01 + r.nextDouble() * (LON_MAX - LON_MIN - 0.02),
        };
    }

    public static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * 6371.0 * Math.asin(Math.sqrt(a));
    }

    private static double headingTo(double lat, double lon, double[] target) {
        double dy = (target[0] - lat) * KM_PER_DEG_LAT;
        double dx = (target[1] - lon) * KM_PER_DEG_LAT * Math.cos(Math.toRadians(lat));
        return (Math.toDegrees(Math.atan2(dx, dy)) + 360) % 360;
    }

    private static double[] move(double lat, double lon, double heading, double km) {
        double rad = Math.toRadians(heading);
        return new double[]{
                lat + km * Math.cos(rad) / KM_PER_DEG_LAT,
                lon + km * Math.sin(rad) / (KM_PER_DEG_LAT * Math.cos(Math.toRadians(lat))),
        };
    }

    private static boolean inside(double[] p) {
        return p[0] >= LAT_MIN && p[0] <= LAT_MAX && p[1] >= LON_MIN && p[1] <= LON_MAX;
    }

    private static double round(double value, int decimals) {
        double f = Math.pow(10, decimals);
        return Math.round(value * f) / f;
    }

    /** Les 720 points (un toutes les 2 min) d'une journée complète. */
    public static List<Point> day(String imei, LocalDate day, ZoneId tz) {
        Random rng = new Random(seed("day:" + imei + ":" + day));
        double[] home = home(imei);
        int departure = 390 + rng.nextInt(91);   // entre 6h30 et 8h00
        int returnTime = 1110 + rng.nextInt(91); // entre 18h30 et 20h00

        double lat = home[0];
        double lon = home[1];
        double heading = rng.nextDouble() * 360;
        String state = "parked";
        int remaining = 0;
        ZonedDateTime start = day.atStartOfDay(tz);
        List<Point> points = new ArrayList<>(POINTS_PER_DAY);

        for (int i = 0; i < POINTS_PER_DAY; i++) {
            int minute = i * STEP_MINUTES;
            double speed = 0;

            if (state.equals("parked") && minute >= departure) {
                state = "driving";
                remaining = 5 + rng.nextInt(21);
            } else if ((state.equals("driving") || state.equals("stopped")) && minute >= returnTime) {
                state = "returning";
            } else if ((state.equals("driving") || state.equals("stopped")) && remaining <= 0) {
                if (state.equals("driving")) {
                    state = "stopped";
                    remaining = 20 + rng.nextInt(101);
                } else {
                    state = "driving";
                    remaining = 5 + rng.nextInt(21);
                }
            }

            if (state.equals("driving")) {
                heading = (heading + rng.nextDouble() * 60 - 30 + 360) % 360;
                speed = 20 + rng.nextDouble() * 40;
                double[] next = move(lat, lon, heading, speed * STEP_MINUTES / 60);
                if (!inside(next)) {
                    heading = headingTo(lat, lon, CENTER); // demi-tour vers le centre-ville
                    next = move(lat, lon, heading, speed * STEP_MINUTES / 60);
                }
                lat = next[0];
                lon = next[1];
            } else if (state.equals("returning")) {
                heading = headingTo(lat, lon, home);
                speed = 30 + rng.nextDouble() * 20;
                double km = speed * STEP_MINUTES / 60;
                if (distanceKm(lat, lon, home[0], home[1]) <= Math.max(km, 0.15)) {
                    lat = home[0];
                    lon = home[1];
                    state = "home";
                } else {
                    double[] next = move(lat, lon, heading, km);
                    lat = next[0];
                    lon = next[1];
                }
            }
            remaining -= STEP_MINUTES;
            points.add(new Point(start.plusMinutes(minute), round(lat, 6), round(lon, 6),
                    round(speed, 1), round(heading, 1)));
        }
        return points;
    }

    /** Statistiques d'une journée (mêmes règles que le backend : services/reports.py). */
    public static final class DayStats {
        public final LocalDate day;
        public final double distanceKm;
        public final int drivingMinutes;
        public final double maxSpeedKmh;

        DayStats(LocalDate day, double distanceKm, int drivingMinutes, double maxSpeedKmh) {
            this.day = day;
            this.distanceKm = distanceKm;
            this.drivingMinutes = drivingMinutes;
            this.maxSpeedKmh = maxSpeedKmh;
        }
    }

    private static final double MIN_SEGMENT_KM = 0.05;  // bruit GPS à l'arrêt ignoré
    private static final double MAX_GAP_MINUTES = 10;

    public static DayStats stats(LocalDate day, List<Point> points) {
        double km = 0;
        double minutes = 0;
        double max = 0;
        for (int i = 0; i < points.size(); i++) {
            Point p = points.get(i);
            max = Math.max(max, p.speedKmh);
            if (i == 0) {
                continue;
            }
            Point a = points.get(i - 1);
            double d = distanceKm(a.latitude, a.longitude, p.latitude, p.longitude);
            if (a.moving || p.moving || d >= MIN_SEGMENT_KM) {
                km += d;
            }
            if (a.moving) {
                minutes += Math.min(ChronoUnit.SECONDS.between(a.time, p.time) / 60.0, MAX_GAP_MINUTES);
            }
        }
        return new DayStats(day, round(km, 1), (int) Math.round(minutes), round(max, 1));
    }

    /** Points du jour jusqu'à maintenant (journée entière si le jour est passé). */
    public static List<Point> history(String imei, LocalDate day, ZonedDateTime now) {
        List<Point> result = new ArrayList<>();
        for (Point p : day(imei, day, now.getZone())) {
            if (!p.time.isAfter(now)) {
                result.add(p);
            }
        }
        return result;
    }

    /** Position à l'instant "now", interpolée entre les deux points voisins. */
    public static Point latest(String imei, ZonedDateTime now) {
        List<Point> points = day(imei, now.toLocalDate(), now.getZone());
        double elapsed = ChronoUnit.SECONDS.between(points.get(0).time, now) / 60.0;
        int index = Math.max(0, Math.min((int) (elapsed / STEP_MINUTES), POINTS_PER_DAY - 1));
        Point current = points.get(index);
        if (index == POINTS_PER_DAY - 1) {
            return new Point(now, current.latitude, current.longitude, current.speedKmh, current.course);
        }
        Point next = points.get(index + 1);
        double ratio = Math.max(0, Math.min(1, (elapsed - index * STEP_MINUTES) / STEP_MINUTES));
        return new Point(now,
                round(current.latitude + (next.latitude - current.latitude) * ratio, 6),
                round(current.longitude + (next.longitude - current.longitude) * ratio, 6),
                next.speedKmh, next.course);
    }
}
