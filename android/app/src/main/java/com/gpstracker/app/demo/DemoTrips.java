package com.gpstracker.app.demo;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Découpage d'une journée en trajets (mêmes règles que le backend, services/trips.py) :
 * un arrêt de 3 min ou plus termine un trajet ; les trajets de moins de 200 m sont ignorés.
 * Classe Java pure : testable avec JUnit.
 */
public final class DemoTrips {

    static final long MIN_STOP_SECONDS = 3 * 60;
    static final double MIN_TRIP_KM = 0.2;

    /** Un trajet : indices de départ et d'arrivée dans la liste des points. */
    public static final class Trip {
        public final DemoSimulation.Point start;
        public final DemoSimulation.Point end;
        public final double distanceKm;
        public final int durationMinutes;
        public final double maxSpeedKmh;
        public final boolean ongoing;

        Trip(List<DemoSimulation.Point> points, boolean ongoing) {
            double km = 0;
            double max = 0;
            for (int i = 0; i < points.size(); i++) {
                DemoSimulation.Point p = points.get(i);
                max = Math.max(max, p.speedKmh);
                if (i > 0) {
                    DemoSimulation.Point a = points.get(i - 1);
                    km += DemoSimulation.distanceKm(a.latitude, a.longitude, p.latitude, p.longitude);
                }
            }
            this.start = points.get(0);
            this.end = points.get(points.size() - 1);
            this.distanceKm = Math.round(km * 10) / 10.0;
            this.durationMinutes = (int) Math.round(ChronoUnit.SECONDS.between(start.time, end.time) / 60.0);
            this.maxSpeedKmh = Math.round(max * 10) / 10.0;
            this.ongoing = ongoing;
        }
    }

    private DemoTrips() {
    }

    public static List<Trip> detect(List<DemoSimulation.Point> points) {
        List<Trip> trips = new ArrayList<>();
        int start = -1;
        int lastMoving = -1;
        for (int i = 0; i < points.size(); i++) {
            DemoSimulation.Point p = points.get(i);
            if (p.moving) {
                if (start < 0) {
                    start = Math.max(i - 1, 0);
                }
                lastMoving = i;
            } else if (start >= 0
                    && ChronoUnit.SECONDS.between(points.get(lastMoving).time, p.time) >= MIN_STOP_SECONDS) {
                trips.add(new Trip(points.subList(start, Math.min(lastMoving + 2, points.size())), false));
                start = -1;
            }
        }
        if (start >= 0) {
            int end = Math.min(lastMoving + 1, points.size() - 1);
            trips.add(new Trip(points.subList(start, end + 1), points.get(points.size() - 1).moving));
        }
        List<Trip> kept = new ArrayList<>();
        for (Trip t : trips) {
            if (t.distanceKm >= MIN_TRIP_KM) {
                kept.add(t);
            }
        }
        return kept;
    }
}
