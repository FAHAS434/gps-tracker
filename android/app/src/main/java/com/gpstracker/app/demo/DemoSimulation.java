package com.gpstracker.app.demo;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Journées simulées pour le MODE DÉMO (sans serveur), sur le réseau routier de
 * Casablanca (DemoRoads) : domicile -> travail -> missions -> retour, en suivant
 * les grands axes, avec feux rouges et vitesses selon la route.
 * Un point toutes les 30 s. Déterministe : même véhicule + même jour = mêmes points.
 * Classe Java pure : testable avec JUnit.
 */
public final class DemoSimulation {

    public static final int STEP_SECONDS = 30;
    public static final int POINTS_PER_DAY = 24 * 3600 / STEP_SECONDS; // 2880

    // Quartiers résidentiels / lieux de travail / destinations (indices de DemoRoads.NODES)
    private static final int[] HOMES = {18, 17, 14, 26, 23, 21, 11, 5, 22, 6};
    private static final int[] WORKS = {0, 1, 4, 15, 24, 25, 20, 12};
    private static final int[] DESTINATIONS = {0, 1, 2, 3, 4, 5, 6, 7, 9, 10, 12, 13, 14, 15, 16, 17, 18, 20, 21,
            22, 23, 24, 25, 26, 27};
    private static final int[] SUNDAY_OUTINGS = {10, 9, 3, 7};

    /** Un point GPS simulé. */
    public static final class Point {
        public final ZonedDateTime time;
        public final double latitude;
        public final double longitude;
        public final double speedKmh;
        public final double course;
        public final boolean moving;
        public final boolean ignition; // contact allumé (aussi aux feux rouges)

        Point(ZonedDateTime time, double latitude, double longitude, double speedKmh, double course,
              boolean ignition) {
            this.time = time;
            this.latitude = latitude;
            this.longitude = longitude;
            this.speedKmh = speedKmh;
            this.course = course;
            this.moving = speedKmh > 0;
            this.ignition = ignition || speedKmh > 0;
        }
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

    private DemoSimulation() {
    }

    // ------------------------------------------------------------------ outils

    static long seed(String text) {
        long h = 1125899906842597L;
        for (int i = 0; i < text.length(); i++) {
            h = 31 * h + text.charAt(i);
        }
        return h;
    }

    public static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * 6371.0 * Math.asin(Math.sqrt(a));
    }

    static double bearing(double lat1, double lon1, double lat2, double lon2) {
        double dy = lat2 - lat1;
        double dx = (lon2 - lon1) * Math.cos(Math.toRadians(lat1));
        return (Math.toDegrees(Math.atan2(dx, dy)) + 360) % 360;
    }

    private static double round(double value, int decimals) {
        double f = Math.pow(10, decimals);
        return Math.round(value * f) / f;
    }

    /** Domicile et lieu de travail du véhicule (stables, tirés de l'IMEI). */
    static int[] profile(String imei) {
        Random r = new Random(seed("profile:" + imei));
        int home = HOMES[r.nextInt(HOMES.length)];
        int work = WORKS[r.nextInt(WORKS.length)];
        return new int[]{home, work};
    }

    /** "Domicile" du véhicule (garé la nuit). */
    public static double[] home(String imei) {
        DemoRoads.Node n = DemoRoads.NODES.get(profile(imei)[0]);
        return new double[]{n.lat, n.lon};
    }

    // ------------------------------------------------------------------ journée

    private static final Map<String, List<Point>> CACHE = new LinkedHashMap<String, List<Point>>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<Point>> eldest) {
            return size() > 48;
        }
    };

    /** Les 2880 points (un toutes les 30 s) d'une journée complète. */
    public static List<Point> day(String imei, LocalDate day, ZoneId tz) {
        String key = imei + "|" + day + "|" + tz.getId();
        synchronized (CACHE) {
            List<Point> cached = CACHE.get(key);
            if (cached != null) {
                return cached;
            }
        }
        List<Point> points = Collections.unmodifiableList(new DayBuilder(imei, day, tz).build());
        synchronized (CACHE) {
            CACHE.put(key, points);
        }
        return points;
    }

    /** Construit une journée : plan des déplacements puis conduite 30 s par 30 s. */
    private static final class DayBuilder {
        final Random rng;
        final ZonedDateTime start;
        final int home;
        final int work;
        final DayOfWeek dow;
        final double[] lat = new double[POINTS_PER_DAY];
        final double[] lon = new double[POINTS_PER_DAY];
        final double[] speed = new double[POINTS_PER_DAY];
        final double[] course = new double[POINTS_PER_DAY];
        final boolean[] ignition = new boolean[POINTS_PER_DAY];
        int slot = 0;      // prochain créneau de 30 s à remplir
        int at;            // carrefour où se trouve le véhicule
        double heading = 0;

        DayBuilder(String imei, LocalDate day, ZoneId tz) {
            rng = new Random(seed("day:" + imei + ":" + day));
            start = day.atStartOfDay(tz);
            int[] p = profile(imei);
            home = p[0];
            work = p[1] == p[0] ? WORKS[0] : p[1];
            dow = day.getDayOfWeek();
            at = home;
        }

        List<Point> build() {
            if (dow == DayOfWeek.SUNDAY) {
                // Dimanche : une sortie l'après-midi
                int outing = SUNDAY_OUTINGS[rng.nextInt(SUNDAY_OUTINGS.length)];
                trip(outing, minutes(15 * 60 + rng.nextInt(61)));
                trip(home, slot + minutes(60 + rng.nextInt(91)));
            } else {
                trip(work, minutes(7 * 60 + rng.nextInt(76)));                 // départ 7h00-8h15
                int missions = dow == DayOfWeek.SATURDAY ? 1 : 2 + rng.nextInt(2);
                int endOfWork = dow == DayOfWeek.SATURDAY ? 13 * 60 : 17 * 60 + 30;
                for (int i = 0; i < missions && slot < minutes(endOfWork - 60); i++) {
                    int dest = destination();
                    trip(dest, slot + minutes(30 + rng.nextInt(91)));         // au travail 30-120 min
                    trip(work, slot + minutes(20 + rng.nextInt(51)));         // sur place 20-70 min
                }
                trip(home, Math.max(slot, minutes(endOfWork + rng.nextInt(91))));
            }
            park(POINTS_PER_DAY);
            List<Point> points = new ArrayList<>(POINTS_PER_DAY);
            for (int i = 0; i < POINTS_PER_DAY; i++) {
                points.add(new Point(start.plusSeconds((long) i * STEP_SECONDS), round(lat[i], 6), round(lon[i], 6),
                        round(speed[i], 1), round(course[i], 1), ignition[i]));
            }
            return points;
        }

        int minutes(int m) {
            return m * 60 / STEP_SECONDS;
        }

        int destination() {
            int d;
            do {
                d = DESTINATIONS[rng.nextInt(DESTINATIONS.length)];
            } while (d == work || d == home || d == at);
            return d;
        }

        /** Garé (contact coupé) jusqu'au créneau "until". */
        void park(int until) {
            DemoRoads.Node n = DemoRoads.NODES.get(at);
            for (; slot < Math.min(until, POINTS_PER_DAY); slot++) {
                lat[slot] = n.lat;
                lon[slot] = n.lon;
                speed[slot] = 0;
                course[slot] = heading;
                ignition[slot] = false;
            }
        }

        /** Trajet jusqu'au carrefour "to", départ au créneau "departure". */
        void trip(int to, int departure) {
            park(departure);
            if (slot >= POINTS_PER_DAY || to == at) {
                return;
            }
            List<DemoRoads.Segment> segments = DemoRoads.route(at, to);
            int i = 0;
            double offset = 0;      // km déjà parcourus sur le segment i
            double v = 0;           // vitesse courante (km/h)
            int redLight = 0;       // créneaux d'attente au feu
            DemoRoads.Segment seg = segments.isEmpty() ? null : segments.get(0);
            double curLat = DemoRoads.NODES.get(at).lat;
            double curLon = DemoRoads.NODES.get(at).lon;

            while (i < segments.size() && slot < POINTS_PER_DAY) {
                if (redLight > 0) {
                    redLight--;
                    v = 0;
                } else {
                    v = nextSpeed(v, seg.kind);
                    double km = v * STEP_SECONDS / 3600.0;
                    while (km > 0 && i < segments.size()) {
                        double remain = seg.km - offset;
                        if (km < remain) {
                            offset += km;
                            km = 0;
                        } else {
                            km -= remain;
                            boolean crossing = seg.endsAtCrossing && seg.kind != DemoRoads.Kind.HIGHWAY;
                            i++;
                            offset = 0;
                            if (i < segments.size()) {
                                seg = segments.get(i);
                                if (crossing && rng.nextDouble() < 0.35) {
                                    redLight = 1 + rng.nextInt(3);  // feu rouge : 30 à 90 s
                                    km = 0;
                                }
                            }
                        }
                    }
                    if (i < segments.size()) {
                        double r = seg.km == 0 ? 0 : offset / seg.km;
                        curLat = seg.lat1 + (seg.lat2 - seg.lat1) * r;
                        curLon = seg.lon1 + (seg.lon2 - seg.lon1) * r;
                        heading = bearing(seg.lat1, seg.lon1, seg.lat2, seg.lon2);
                    } else {
                        curLat = seg.lat2;
                        curLon = seg.lon2;
                    }
                }
                lat[slot] = curLat;
                lon[slot] = curLon;
                speed[slot] = v;
                course[slot] = heading;
                ignition[slot] = true;
                slot++;
            }
            at = to;
        }

        /** Vitesse lissée selon le type de route (km/h). */
        double nextSpeed(double current, DemoRoads.Kind kind) {
            double target;
            switch (kind) {
                case HIGHWAY: target = 70 + rng.nextDouble() * 25; break;
                case BOULEVARD: target = 32 + rng.nextDouble() * 28; break;
                default: target = 22 + rng.nextDouble() * 18; break;
            }
            if (current == 0) {
                return Math.min(target, 15 + rng.nextDouble() * 10); // démarrage
            }
            return current + Math.max(-15, Math.min(20, target - current));
        }
    }

    // ------------------------------------------------------------------ requêtes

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
        double elapsed = ChronoUnit.MILLIS.between(points.get(0).time, now) / 1000.0;
        int index = Math.max(0, Math.min((int) (elapsed / STEP_SECONDS), POINTS_PER_DAY - 1));
        Point current = points.get(index);
        if (index == POINTS_PER_DAY - 1) {
            return new Point(now, current.latitude, current.longitude, current.speedKmh, current.course,
                    current.ignition);
        }
        Point next = points.get(index + 1);
        double ratio = Math.max(0, Math.min(1, (elapsed - (double) index * STEP_SECONDS) / STEP_SECONDS));
        return new Point(now,
                round(current.latitude + (next.latitude - current.latitude) * ratio, 6),
                round(current.longitude + (next.longitude - current.longitude) * ratio, 6),
                current.speedKmh, current.course, current.ignition);
    }

    private static final double MIN_SEGMENT_KM = 0.05;  // bruit GPS à l'arrêt ignoré
    private static final double MAX_GAP_MINUTES = 10;

    /** Distance, temps de conduite et vitesse max (mêmes règles que le backend). */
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
}
