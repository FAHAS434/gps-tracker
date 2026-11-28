package com.gpstracker.app.demo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.Test;

public class DemoBackendTest {

    private static final ZoneId TZ = ZoneId.of("Africa/Casablanca");
    private static final ZonedDateTime NIGHT = ZonedDateTime.of(2026, 11, 20, 3, 0, 0, 0, TZ);
    private static final ZonedDateTime EVENING = ZonedDateTime.of(2026, 11, 20, 21, 0, 0, 0, TZ);
    private static final Map<String, String> NO_QUERY = Collections.emptyMap();

    private static DemoBackend.Reply call(DemoBackend b, String method, String path, ZonedDateTime now) {
        return b.handle(method, path, NO_QUERY, "", now);
    }

    private static JsonElement json(DemoBackend.Reply r) {
        return JsonParser.parseString(r.json);
    }

    @Test
    public void simulationIsDeterministicAndStaysInCasablanca() {
        LocalDate day = LocalDate.of(2026, 11, 20);
        List<DemoSimulation.Point> a = DemoSimulation.day("DEMO000000000001", day, TZ);
        List<DemoSimulation.Point> b = DemoSimulation.day("DEMO000000000001", day, TZ);
        assertEquals(720, a.size());
        for (int i = 0; i < a.size(); i++) {
            assertEquals(a.get(i).latitude, b.get(i).latitude, 0);
            assertTrue(a.get(i).latitude >= 33.48 && a.get(i).latitude <= 33.585);
            assertTrue(a.get(i).longitude >= -7.70 && a.get(i).longitude <= -7.48);
        }
        // garé la nuit, a roulé dans la journée, revenu au même endroit
        assertFalse(a.get(0).moving);
        assertEquals(a.get(0).latitude, a.get(719).latitude, 1e-9);
        assertTrue(a.stream().anyMatch(p -> p.moving));
    }

    @Test
    public void threeVehiclesAndUser() {
        DemoBackend b = new DemoBackend(NIGHT);
        assertEquals(3, json(call(b, "GET", "/vehicles", NIGHT)).getAsJsonArray().size());
        assertEquals("client", json(call(b, "GET", "/auth/me", NIGHT)).getAsJsonObject().get("role").getAsString());
    }

    @Test
    public void positionAndHistory() {
        DemoBackend b = new DemoBackend(NIGHT);
        JsonObject pos = json(call(b, "GET", "/vehicles/1/position", EVENING)).getAsJsonObject();
        assertTrue(pos.get("simulated").getAsBoolean());
        double lat = pos.get("latitude").getAsDouble();
        assertTrue(lat > 33.4 && lat < 33.6);

        DemoBackend.Reply past = b.handle("GET", "/vehicles/2/history", Map.of("date", "2026-11-19"), "", EVENING);
        assertEquals(720, json(past).getAsJsonObject().get("count").getAsInt());
        DemoBackend.Reply today = b.handle("GET", "/vehicles/2/history", Map.of("date", "2026-11-20"), "", NIGHT);
        assertEquals(91, json(today).getAsJsonObject().get("count").getAsInt()); // 00:00 -> 03:00 inclus
        assertEquals(422, b.handle("GET", "/vehicles/2/history", Map.of("date", "2026-11-21"), "", NIGHT).code);
        assertEquals(422, b.handle("GET", "/vehicles/2/history", Map.of("date", "abc"), "", NIGHT).code);
        assertEquals(404, call(b, "GET", "/vehicles/9/position", NIGHT).code);
    }

    @Test
    public void alertsIncludeIgnitionOverspeedAndZone() {
        DemoBackend b = new DemoBackend(NIGHT);
        JsonArray alerts = json(b.handle("GET", "/alerts", Map.of("limit", "500"), "", EVENING)).getAsJsonArray();
        String all = alerts.toString();
        assertTrue(all.contains("\"ignition_on\""));
        assertTrue(all.contains("\"overspeed\""));        // Dacia limitée à 50 km/h
        assertTrue(all.contains("\"geofence_exit\""));    // zone "Maison" de la Dacia
        assertTrue(all.contains("\"Maison\""));
        // plus récentes d'abord
        String first = alerts.get(0).getAsJsonObject().get("occurred_at").getAsString();
        String last = alerts.get(alerts.size() - 1).getAsJsonObject().get("occurred_at").getAsString();
        assertTrue(first.compareTo(last) > 0);

        int id = alerts.get(0).getAsJsonObject().get("id").getAsInt();
        assertEquals(200, b.handle("POST", "/alerts/mark-read", NO_QUERY, "{\"ids\":[" + id + "]}", EVENING).code);
        JsonObject again = json(b.handle("GET", "/alerts", Map.of("limit", "1"), "", EVENING))
                .getAsJsonArray().get(0).getAsJsonObject();
        assertEquals(id, again.get("id").getAsInt());
        assertTrue(again.get("read").getAsBoolean());
    }

    @Test
    public void zonesCreateAndDelete() {
        DemoBackend b = new DemoBackend(NIGHT);
        assertEquals(1, json(call(b, "GET", "/vehicles/1/zones", NIGHT)).getAsJsonArray().size());
        DemoBackend.Reply created = b.handle("POST", "/vehicles/2/zones", NO_QUERY,
                "{\"name\":\"Dépôt\",\"latitude\":33.57,\"longitude\":-7.59,\"radius_m\":500}", NIGHT);
        assertEquals(201, created.code);
        int zoneId = json(created).getAsJsonObject().get("id").getAsInt();
        assertEquals(422, b.handle("POST", "/vehicles/2/zones", NO_QUERY,
                "{\"name\":\"X\",\"latitude\":33.57,\"longitude\":-7.59,\"radius_m\":10}", NIGHT).code);
        assertEquals(204, call(b, "DELETE", "/zones/" + zoneId, NIGHT).code);
        assertEquals(404, call(b, "DELETE", "/zones/" + zoneId, NIGHT).code);
        assertEquals(0, json(call(b, "GET", "/vehicles/2/zones", NIGHT)).getAsJsonArray().size());
    }

    @Test
    public void engineRefusedWhenMovingAllowedWhenParked() {
        DemoBackend b = new DemoBackend(NIGHT);
        ZonedDateTime moving = null;
        for (DemoSimulation.Point p : DemoSimulation.day("DEMO000000000001", NIGHT.toLocalDate(), TZ)) {
            if (p.speedKmh > 20) {
                moving = p.time;
                break;
            }
        }
        DemoBackend.Reply refused = call(b, "POST", "/vehicles/1/engine-stop", moving);
        assertEquals(409, refused.code);
        assertTrue(refused.json.contains("en mouvement"));
        assertEquals(200, call(b, "POST", "/vehicles/1/engine-stop", NIGHT).code);
        JsonObject status = json(call(b, "GET", "/vehicles/1/engine-commands", NIGHT)).getAsJsonObject();
        assertTrue(status.get("engine_stopped").getAsBoolean());
        assertEquals(2, status.getAsJsonArray("commands").size()); // refus + coupure, journalisés
    }

    @Test
    public void mileageReports() {
        DemoBackend b = new DemoBackend(NIGHT);
        JsonObject daily = json(b.handle("GET", "/vehicles/1/reports/daily", Map.of("month", "2026-11"), "", EVENING))
                .getAsJsonObject();
        JsonArray days = daily.getAsJsonArray("days");
        assertEquals(20, days.size());                                   // 1er -> 20 novembre
        double sum = 0;
        for (JsonElement d : days) {
            double km = d.getAsJsonObject().get("distance_km").getAsDouble();
            assertTrue("km=" + km, km > 40 && km < 250);                  // journée simulée réaliste
            sum += km;
        }
        assertEquals(sum, daily.get("total_km").getAsDouble(), 0.11);

        JsonObject year = json(b.handle("GET", "/vehicles/1/reports/monthly", Map.of("year", "2026"), "", EVENING))
                .getAsJsonObject();
        JsonArray months = year.getAsJsonArray("months");
        assertEquals(11, months.size());                                 // janvier -> novembre
        assertEquals(daily.get("total_km").getAsDouble(),
                months.get(10).getAsJsonObject().get("distance_km").getAsDouble(), 0.11);

        assertEquals(422, b.handle("GET", "/vehicles/1/reports/daily", Map.of("month", "2026-12"), "", EVENING).code);
        assertEquals(422, b.handle("GET", "/vehicles/1/reports/monthly", Map.of("year", "2027"), "", EVENING).code);
    }

    @Test
    public void vehicleRequestsInDemo() {
        DemoBackend b = new DemoBackend(NIGHT);
        String body = "{\"brand\":\"Dacia\",\"model\":\"Logan\",\"plate\":\" 12345-a-1 \"}";
        DemoBackend.Reply created = b.handle("POST", "/vehicle-requests", NO_QUERY, body, NIGHT);
        assertEquals(201, created.code);
        JsonObject req = json(created).getAsJsonObject();
        assertEquals("12345-A-1", req.get("plate").getAsString());
        assertEquals("pending", req.get("status").getAsString());
        assertEquals(1, json(call(b, "GET", "/vehicle-requests", NIGHT)).getAsJsonArray().size());
        assertEquals(422, b.handle("POST", "/vehicle-requests", NO_QUERY, "{\"brand\":\"\"}", NIGHT).code);
        for (int i = 0; i < 4; i++) {
            assertEquals(201, b.handle("POST", "/vehicle-requests", NO_QUERY, body, NIGHT).code);
        }
        assertEquals(409, b.handle("POST", "/vehicle-requests", NO_QUERY, body, NIGHT).code); // 5 en attente max
        // toujours aucun véhicule créé par le client
        assertEquals(3, json(call(b, "GET", "/vehicles", NIGHT)).getAsJsonArray().size());
    }

    @Test
    public void noUpdateInDemo() {
        DemoBackend b = new DemoBackend(NIGHT);
        assertEquals(0, json(call(b, "GET", "/app/version", NIGHT)).getAsJsonObject().get("version_code").getAsInt());
    }

    @Test
    public void unavailableFeaturesAnswerClearly() {
        DemoBackend b = new DemoBackend(NIGHT);
        assertEquals(409, call(b, "POST", "/vehicles/1/share", NIGHT).code);
        assertEquals(409, call(b, "POST", "/auth/change-password", NIGHT).code);
        assertEquals(404, call(b, "GET", "/inconnu", NIGHT).code);
    }
}
