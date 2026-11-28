package com.gpstracker.app.demo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/** Trajets réalistes du mode démo : sur les routes, plusieurs trajets par jour. */
public class DemoRoadsTest {

    private static final ZoneId TZ = ZoneId.of("Africa/Casablanca");
    private static final String[] IMEIS = {"DEMO000000000001", "DEMO000000000002", "DEMO000000000003"};

    private static double distanceToNetworkKm(double lat, double lon) {
        double best = Double.MAX_VALUE;
        for (DemoRoads.Edge e : DemoRoads.EDGES) {
            for (int k = 1; k < e.shape.length; k++) {
                best = Math.min(best, DemoRoads.distanceToSegmentKm(lat, lon, e.shape[k - 1], e.shape[k]));
            }
        }
        return best;
    }

    @Test
    public void networkIsConnected() {
        int n = DemoRoads.NODES.size();
        for (int a = 0; a < n; a++) {
            for (int b = 0; b < n; b++) {
                if (a != b) {
                    assertFalse("pas de chemin " + a + " -> " + b, DemoRoads.route(a, b).isEmpty());
                }
            }
        }
    }

    @Test
    public void routeFollowsRoadsAndPrefersHighwayForLongTrips() {
        // Lissasfa (16) -> Aïn Sebaâ (24) : traversée de la ville par l'autoroute urbaine
        List<DemoRoads.Segment> route = DemoRoads.route(16, 24);
        assertTrue(route.stream().anyMatch(s -> s.kind == DemoRoads.Kind.HIGHWAY));
        DemoRoads.Segment first = route.get(0);
        DemoRoads.Segment last = route.get(route.size() - 1);
        assertEquals(DemoRoads.NODES.get(16).lat, first.lat1, 1e-9);
        assertEquals(DemoRoads.NODES.get(24).lat, last.lat2, 1e-9);
        for (int i = 1; i < route.size(); i++) {            // segments bout à bout
            assertEquals(route.get(i - 1).lat2, route.get(i).lat1, 1e-9);
            assertEquals(route.get(i - 1).lon2, route.get(i).lon1, 1e-9);
        }
    }

    @Test
    public void everyPointIsOnARoadAndNoTeleportation() {
        for (String imei : IMEIS) {
            for (int d = 1; d <= 14; d++) {
                List<DemoSimulation.Point> pts = DemoSimulation.day(imei, LocalDate.of(2026, 11, d), TZ);
                for (int i = 0; i < pts.size(); i++) {
                    DemoSimulation.Point p = pts.get(i);
                    assertTrue("point hors route", distanceToNetworkKm(p.latitude, p.longitude) < 0.01);
                    if (i > 0) {
                        DemoSimulation.Point a = pts.get(i - 1);
                        double km = DemoSimulation.distanceKm(a.latitude, a.longitude, p.latitude, p.longitude);
                        assertTrue("saut de " + km + " km en 30 s", km <= 95 * 30 / 3600.0 + 0.01);
                    }
                }
            }
        }
    }

    @Test
    public void severalTripsPerDayAndBackHomeAtNight() {
        for (String imei : IMEIS) {
            double[] home = DemoSimulation.home(imei);
            for (int d = 2; d <= 7; d++) {                          // lundi 2 -> samedi 7 novembre 2026
                LocalDate day = LocalDate.of(2026, 11, d);
                List<DemoSimulation.Point> pts = DemoSimulation.day(imei, day, TZ);
                List<DemoTrips.Trip> trips = DemoTrips.detect(pts);
                int expected = day.getDayOfWeek() == DayOfWeek.SATURDAY ? 4 : 6;
                assertTrue(imei + " " + day + " : " + trips.size() + " trajets", trips.size() >= expected);
                DemoSimulation.Point night = pts.get(pts.size() - 1);
                assertEquals(home[0], night.latitude, 1e-6);         // garé au domicile la nuit
                assertEquals(home[1], night.longitude, 1e-6);
                for (DemoTrips.Trip t : trips) {
                    assertTrue(t.distanceKm >= 0.2 && t.durationMinutes > 0 && !t.ongoing);
                }
            }
            // dimanche : une sortie aller-retour
            assertEquals(2, DemoTrips.detect(DemoSimulation.day(imei, LocalDate.of(2026, 11, 8), TZ)).size());
        }
    }

    @Test
    public void redLightsKeepIgnitionOnAndDoNotSplitTrips() {
        List<DemoSimulation.Point> pts = DemoSimulation.day(IMEIS[0], LocalDate.of(2026, 11, 3), TZ);
        int redLights = 0;
        for (int i = 1; i < pts.size() - 1; i++) {
            DemoSimulation.Point p = pts.get(i);
            if (!p.moving && p.ignition) {
                redLights++;                                         // arrêt contact allumé = feu rouge
            }
        }
        assertTrue("aucun feu rouge simulé", redLights > 5);
        // les feux (< 3 min) ne coupent pas les trajets : autant de trajets que de déplacements prévus
        assertTrue(DemoTrips.detect(pts).size() <= 8);
    }

    @Test
    public void addressesUseAreaAndRoadNames() {
        DemoRoads.Node twin = DemoRoads.NODES.get(4);
        assertEquals("Twin Center, Casablanca", DemoRoads.address(twin.lat, twin.lon));
        // au milieu du boulevard Zerktouni (entre Twin Center et la mosquée)
        String a = DemoRoads.address(33.5911, -7.6315);
        assertTrue(a, a.startsWith("Boulevard Zerktouni, "));
        assertTrue(a.endsWith(", Casablanca"));
    }

    @Test
    public void backendServesTripsAndStatus() {
        ZonedDateTime evening = ZonedDateTime.of(2026, 11, 3, 21, 0, 0, 0, TZ);
        DemoBackend b = new DemoBackend(evening);
        Map<String, String> q = Collections.singletonMap("date", "2026-11-03");
        JsonObject day = JsonParser.parseString(b.handle("GET", "/vehicles/1/trips", q, "", evening).json)
                .getAsJsonObject();
        JsonArray trips = day.getAsJsonArray("trips");
        JsonObject summary = day.getAsJsonObject("summary");
        assertTrue(trips.size() >= 6);
        assertEquals(trips.size(), summary.get("trips").getAsInt());
        assertEquals(trips.size() - 1, summary.get("stops").getAsInt());
        JsonObject first = trips.get(0).getAsJsonObject();
        assertTrue(first.getAsJsonObject("start").get("address").getAsString().endsWith("Casablanca"));

        JsonObject status = JsonParser.parseString(b.handle("GET", "/vehicles/1/status",
                Collections.emptyMap(), "", evening).json).getAsJsonObject();
        assertFalse(status.get("moving").getAsBoolean());                // 21h : rentré
        assertFalse(status.get("stopped_since").isJsonNull());
        assertEquals(12.6, status.getAsJsonObject("device").get("external_voltage").getAsDouble(), 0);
        assertEquals(404, b.handle("GET", "/vehicles/4/status", Collections.emptyMap(), "", evening).code);
    }
}
