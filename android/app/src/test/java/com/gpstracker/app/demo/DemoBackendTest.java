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

    // ---------- Compte "Admin démo" ----------

    private static DemoBackend.Reply send(DemoBackend b, String method, String path, String body) {
        return b.handle(method, path, NO_QUERY, body, NIGHT);
    }

    @Test
    public void adminDemoManagesClientsAndVehicles() {
        DemoBackend b = new DemoBackend(NIGHT);
        b.setAdmin(true);
        assertEquals("admin", json(call(b, "GET", "/auth/me", NIGHT)).getAsJsonObject().get("role").getAsString());
        assertEquals(4, json(call(b, "GET", "/vehicles", NIGHT)).getAsJsonArray().size());   // tous les véhicules
        assertEquals(2, json(b.handle("GET", "/users", Map.of("role", "client"), "", NIGHT)).getAsJsonArray().size());

        DemoBackend.Reply created = send(b, "POST", "/users",
                "{\"name\":\"Karim\",\"email\":\"Karim@Test.ma\",\"phone\":\"0612345678\",\"password\":\"Secret123\",\"role\":\"client\"}");
        assertEquals(201, created.code);
        int karim = json(created).getAsJsonObject().get("id").getAsInt();
        assertEquals("karim@test.ma", json(created).getAsJsonObject().get("email").getAsString());
        assertEquals(409, send(b, "POST", "/users",
                "{\"name\":\"X\",\"email\":\"karim@test.ma\",\"password\":\"Secret123\"}").code);
        assertEquals(422, send(b, "POST", "/users", "{\"name\":\"X\",\"email\":\"x@test.ma\",\"password\":\"court\"}").code);
        JsonObject edited = json(send(b, "PATCH", "/users/" + karim, "{\"name\":\"Karim B.\",\"phone\":\"+212 6 68 47 66 89\"}")).getAsJsonObject();
        assertEquals("Karim B.", edited.get("name").getAsString());

        String vehicle = "{\"name\":\"Dacia Duster\",\"brand\":\"Dacia\",\"model\":\"Duster\",\"plate\":\"777-H-6\","
                + "\"imei\":\"490154203237518\",\"user_id\":" + karim + ",\"speed_limit_kmh\":90}";
        DemoBackend.Reply v = send(b, "POST", "/vehicles", vehicle);
        assertEquals(201, v.code);
        int vid = json(v).getAsJsonObject().get("id").getAsInt();
        assertEquals(409, send(b, "POST", "/vehicles", vehicle).code);                       // plaque / IMEI en double
        assertEquals(422, send(b, "POST", "/vehicles", vehicle.replace("\"user_id\":" + karim, "\"user_id\":2")).code); // pas un client
        JsonObject patched = json(send(b, "PATCH", "/vehicles/" + vid, "{\"speed_limit_kmh\":110,\"user_id\":3}")).getAsJsonObject();
        assertEquals(110, patched.get("speed_limit_kmh").getAsInt());
        assertEquals(3, patched.get("user_id").getAsInt());
        // un boîtier ajouté par l'admin émet aussitôt en démo
        assertEquals(200, call(b, "GET", "/vehicles/" + vid + "/position", NIGHT).code);
    }

    @Test
    public void adminDemoFleetAndRequests() {
        DemoBackend b = new DemoBackend(NIGHT);
        send(b, "POST", "/vehicle-requests", "{\"brand\":\"Renault\",\"model\":\"Clio\",\"plate\":\"1-A-1\"}"); // client
        b.setAdmin(true);
        JsonArray fleet = json(call(b, "GET", "/fleet/positions", NIGHT)).getAsJsonArray();
        assertEquals(4, fleet.size());
        int online = 0;
        for (JsonElement e : fleet) {
            JsonObject o = e.getAsJsonObject();
            if (o.get("status").getAsString().equals("online")) {
                online++;
                assertTrue(o.has("latitude"));
            } else {
                assertEquals("no_position", o.get("status").getAsString());  // la Fiat de Société Atlas
                assertEquals("Société Atlas", o.get("owner_name").getAsString());
            }
        }
        assertEquals(3, online);
        assertEquals(404, call(b, "GET", "/vehicles/4/position", NIGHT).code);

        JsonArray pending = json(b.handle("GET", "/vehicle-requests", Map.of("status", "pending"), "", NIGHT)).getAsJsonArray();
        assertEquals(1, pending.size());
        int rid = pending.get(0).getAsJsonObject().get("id").getAsInt();
        assertEquals("done", json(send(b, "POST", "/vehicle-requests/" + rid + "/done", "")).getAsJsonObject().get("status").getAsString());
        assertEquals(0, json(b.handle("GET", "/vehicle-requests", Map.of("status", "pending"), "", NIGHT)).getAsJsonArray().size());
    }

    @Test
    public void clientDemoNeverReachesAdminRoutes() {
        DemoBackend b = new DemoBackend(NIGHT);   // "Client démo"
        assertEquals(403, call(b, "GET", "/users", NIGHT).code);
        assertEquals(403, send(b, "POST", "/users", "{}").code);
        assertEquals(403, send(b, "POST", "/vehicles", "{}").code);
        assertEquals(403, send(b, "PATCH", "/vehicles/1", "{\"speed_limit_kmh\":90}").code);
        assertEquals(403, send(b, "POST", "/vehicle-requests/1/done", "").code);
        assertEquals(404, call(b, "GET", "/vehicles/4/position", NIGHT).code);   // véhicule d'un autre client
        assertEquals(3, json(call(b, "GET", "/fleet/positions", NIGHT)).getAsJsonArray().size()); // les siens
        // Régression : les routes client (zones, moteur) fonctionnent toujours
        assertEquals(201, send(b, "POST", "/vehicles/2/zones",
                "{\"name\":\"Dépôt\",\"latitude\":33.57,\"longitude\":-7.59,\"radius_m\":500}").code);
        assertEquals(200, send(b, "POST", "/vehicles/1/engine-stop", "").code);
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
