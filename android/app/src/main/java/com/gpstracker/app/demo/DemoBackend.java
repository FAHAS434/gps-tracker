package com.gpstracker.app.demo;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Faux serveur du MODE DÉMO : répond aux mêmes routes que l'API FastAPI, avec
 * 3 véhicules simulés autour de Casablanca. Les zones, alertes lues et l'état
 * moteur sont gardés en mémoire (perdus à la fermeture de l'app).
 * Classe Java pure (sans Android) : testable avec JUnit.
 */
public class DemoBackend {

    /** Réponse HTTP simulée. */
    public static final class Reply {
        public final int code;
        public final String json;

        Reply(int code, String json) {
            this.code = code;
            this.json = json;
        }
    }

    static final class DemoVehicle {
        final int id;
        final String name;
        final String plate;
        final String imei;
        final Integer speedLimit;

        DemoVehicle(int id, String name, String plate, String imei, Integer speedLimit) {
            this.id = id;
            this.name = name;
            this.plate = plate;
            this.imei = imei;
            this.speedLimit = speedLimit;
        }
    }

    static final class DemoZone {
        final int id;
        final int vehicleId;
        final String name;
        final double latitude;
        final double longitude;
        final int radiusM;
        final ZonedDateTime createdAt; // pas d'alerte avant la création de la zone

        DemoZone(int id, int vehicleId, String name, double latitude, double longitude, int radiusM,
                 ZonedDateTime createdAt) {
            this.id = id;
            this.vehicleId = vehicleId;
            this.name = name;
            this.latitude = latitude;
            this.longitude = longitude;
            this.radiusM = radiusM;
            this.createdAt = createdAt;
        }
    }

    public static final int USER_ID = 1;
    // Arrays.asList et non List.of : List.of n'existe qu'à partir d'Android 11 (API 30)
    static final List<DemoVehicle> VEHICLES = Arrays.asList(
            new DemoVehicle(1, "Dacia Logan", "12345-A-1", "DEMO000000000001", 50),
            new DemoVehicle(2, "Renault Kangoo", "23456-B-1", "DEMO000000000002", 80),
            new DemoVehicle(3, "Peugeot 208", "34567-D-6", "DEMO000000000003", null));

    private static final List<String> ALERT_TYPES =
            Arrays.asList("ignition_on", "overspeed", "power_cut", "geofence_enter", "geofence_exit");
    private static final int OVERSPEED_HYSTERESIS = 5;
    private static final DateTimeFormatter ISO = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private final Gson gson = new Gson();
    private final List<DemoZone> zones = new ArrayList<>();
    private final Set<Integer> readAlerts = new HashSet<>();
    private final Map<Integer, Boolean> engineStopped = new HashMap<>();
    private final Map<Integer, List<Map<String, Object>>> engineLog = new HashMap<>();
    private int nextZoneId = 1;
    private int nextCommandId = 1;

    public DemoBackend(ZonedDateTime now) {
        // Zone de démonstration : le "domicile" de la Dacia (alertes de sortie le matin, d'entrée le soir)
        double[] home = DemoSimulation.home(VEHICLES.get(0).imei);
        zones.add(new DemoZone(nextZoneId++, 1, "Maison", home[0], home[1], 300, now.minusDays(2)));
    }

    // ------------------------------------------------------------------ routage

    public synchronized Reply handle(String method, String path, Map<String, String> query, String body,
                                     ZonedDateTime now) {
        String[] p = path.replaceAll("^/+|/+$", "").split("/");
        try {
            if (is(method, "POST", p, "auth", "login")) {
                return ok(map("access_token", "demo-token", "token_type", "bearer", "expires_in", 30 * 24 * 3600));
            }
            if (is(method, "GET", p, "app", "version")) {
                return ok(map("version_code", 0, "version_name", "", "download_url", "", "release_notes", ""));
            }
            if (is(method, "GET", p, "auth", "me")) {
                return ok(map("id", USER_ID, "name", "Client démo", "email", "demo@gps-tracker.ma", "role", "client"));
            }
            if (is(method, "POST", p, "auth", "change-password")) {
                return error(409, "Indisponible en mode démo");
            }
            if (is(method, "GET", p, "vehicles")) {
                List<Object> list = new ArrayList<>();
                for (DemoVehicle v : VEHICLES) {
                    list.add(vehicleJson(v));
                }
                return ok(list);
            }
            if (is(method, "POST", p, "vehicle-requests")) {
                return createVehicleRequest(body, now);
            }
            if (is(method, "GET", p, "vehicle-requests")) {
                List<Object> list = new ArrayList<>(vehicleRequests);
                Collections.reverse(list); // plus récentes d'abord
                return ok(list);
            }
            if (is(method, "GET", p, "alerts")) {
                return alerts(query, now);
            }
            if (is(method, "POST", p, "alerts", "mark-read")) {
                return markRead(body);
            }
            if (method.equals("DELETE") && p.length == 2 && p[0].equals("zones")) {
                return deleteZone(Integer.parseInt(p[1]));
            }
            if (p.length >= 2 && p[0].equals("vehicles")) {
                DemoVehicle v = vehicle(Integer.parseInt(p[1]));
                if (v == null) {
                    return error(404, "Véhicule introuvable");
                }
                String action = p.length >= 3 ? p[2] : "";
                switch (method + " " + action) {
                    case "GET ":
                        return ok(vehicleJson(v));
                    case "GET position":
                        return ok(positionJson(v, DemoSimulation.latest(v.imei, now), true));
                    case "GET history":
                        return history(v, query.get("date"), now);
                    case "GET zones":
                        return ok(zonesOf(v, now));
                    case "POST zones":
                        return createZone(v, body, now);
                    case "GET engine-commands":
                        return engineStatus(v);
                    case "POST engine-stop":
                        return engine(v, true, now);
                    case "POST engine-resume":
                        return engine(v, false, now);
                    case "POST share":
                        return error(409, "Partage indisponible en mode démo");
                    case "GET reports":
                        return report(v, p.length >= 4 ? p[3] : "", query, now);
                    default:
                        break;
                }
            }
        } catch (NumberFormatException e) {
            return error(404, "Introuvable");
        }
        return error(404, "Introuvable (mode démo)");
    }

    private static boolean is(String method, String expected, String[] parts, String... path) {
        if (!method.equals(expected) || parts.length != path.length) {
            return false;
        }
        for (int i = 0; i < path.length; i++) {
            if (!parts[i].equals(path[i])) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ véhicules & positions

    static DemoVehicle vehicle(int id) {
        for (DemoVehicle v : VEHICLES) {
            if (v.id == id) {
                return v;
            }
        }
        return null;
    }

    private Map<String, Object> vehicleJson(DemoVehicle v) {
        return map("id", v.id, "name", v.name, "plate", v.plate, "imei", v.imei, "user_id", USER_ID,
                "speed_limit_kmh", v.speedLimit);
    }

    private Map<String, Object> positionJson(DemoVehicle v, DemoSimulation.Point pt, boolean withVehicle) {
        Map<String, Object> m = map("timestamp", ISO.format(pt.time), "latitude", pt.latitude,
                "longitude", pt.longitude, "speed_kmh", pt.speedKmh, "course", pt.course,
                "moving", pt.moving, "ignition", pt.moving);
        if (withVehicle) {
            m.put("vehicle_id", v.id);
            m.put("simulated", true);
        }
        return m;
    }

    private Reply history(DemoVehicle v, String dateText, ZonedDateTime now) {
        LocalDate day;
        try {
            day = LocalDate.parse(dateText == null ? "" : dateText);
        } catch (DateTimeParseException e) {
            return error(422, "Date invalide (format YYYY-MM-DD)");
        }
        if (day.isAfter(now.toLocalDate())) {
            return error(422, "La date ne peut pas être dans le futur");
        }
        List<Object> positions = new ArrayList<>();
        for (DemoSimulation.Point pt : DemoSimulation.history(v.imei, day, now)) {
            positions.add(positionJson(v, pt, false));
        }
        return ok(map("vehicle_id", v.id, "date", day.toString(), "simulated", true,
                "count", positions.size(), "positions", positions));
    }

    // ------------------------------------------------------------------ zones

    private List<Object> zonesOf(DemoVehicle v, ZonedDateTime now) {
        List<Object> list = new ArrayList<>();
        DemoSimulation.Point pos = DemoSimulation.latest(v.imei, now);
        for (DemoZone z : zones) {
            if (z.vehicleId == v.id) {
                boolean inside = DemoSimulation.distanceKm(z.latitude, z.longitude, pos.latitude, pos.longitude) * 1000
                        <= z.radiusM;
                list.add(map("id", z.id, "vehicle_id", z.vehicleId, "name", z.name, "latitude", z.latitude,
                        "longitude", z.longitude, "radius_m", z.radiusM, "alert_on_enter", true,
                        "alert_on_exit", true, "inside", inside));
            }
        }
        return list;
    }

    private Reply createZone(DemoVehicle v, String body, ZonedDateTime now) {
        JsonObject o;
        try {
            o = JsonParser.parseString(body == null ? "" : body).getAsJsonObject();
        } catch (RuntimeException e) {
            return error(422, "Corps de requête invalide");
        }
        String name = o.has("name") ? o.get("name").getAsString().trim() : "";
        int radius = o.has("radius_m") ? o.get("radius_m").getAsInt() : 0;
        if (name.isEmpty() || radius < 50 || radius > 50_000 || !o.has("latitude") || !o.has("longitude")) {
            return error(422, "Zone invalide");
        }
        DemoZone z = new DemoZone(nextZoneId++, v.id, name, o.get("latitude").getAsDouble(),
                o.get("longitude").getAsDouble(), radius, now);
        zones.add(z);
        for (Object zone : zonesOf(v, now)) {
            if (((Map<?, ?>) zone).get("id").equals(z.id)) {
                return reply(201, zone);
            }
        }
        return error(500, "Erreur");
    }

    private Reply deleteZone(int zoneId) {
        boolean removed = zones.removeIf(z -> z.id == zoneId);
        return removed ? new Reply(204, "") : error(404, "Zone introuvable");
    }

    // ------------------------------------------------------------------ alertes

    /** Alertes d'hier et d'aujourd'hui, recalculées à partir des points simulés. */
    List<Map<String, Object>> computeAlerts(ZonedDateTime now) {
        List<Map<String, Object>> alerts = new ArrayList<>();
        for (DemoVehicle v : VEHICLES) {
            List<DemoSimulation.Point> points = new ArrayList<>(
                    DemoSimulation.day(v.imei, now.toLocalDate().minusDays(1), now.getZone()));
            points.addAll(DemoSimulation.history(v.imei, now.toLocalDate(), now));
            List<DemoZone> vehicleZones = new ArrayList<>();
            for (DemoZone z : zones) {
                if (z.vehicleId == v.id) {
                    vehicleZones.add(z);
                }
            }
            boolean ignition = points.get(0).moving;
            boolean overspeed = false;
            Map<Integer, Boolean> inside = new HashMap<>();

            for (DemoSimulation.Point pt : points) {
                if (pt.moving && !ignition) {
                    alerts.add(alert(v, "ignition_on", pt, v.name + " : contact allumé", null, null));
                }
                ignition = pt.moving;

                if (v.speedLimit != null) {
                    if (pt.speedKmh > v.speedLimit && !overspeed) {
                        alerts.add(alert(v, "overspeed", pt, v.name + " : survitesse", v.speedLimit, null));
                        overspeed = true;
                    } else if (overspeed && pt.speedKmh <= v.speedLimit - OVERSPEED_HYSTERESIS) {
                        overspeed = false;
                    }
                }

                for (DemoZone z : vehicleZones) {
                    if (pt.time.isBefore(z.createdAt)) {
                        continue;
                    }
                    boolean in = DemoSimulation.distanceKm(z.latitude, z.longitude, pt.latitude, pt.longitude) * 1000
                            <= z.radiusM;
                    Boolean previous = inside.put(z.id, in);
                    if (previous != null && previous != in) {
                        alerts.add(alert(v, in ? "geofence_enter" : "geofence_exit", pt,
                                v.name + (in ? " : entrée dans la zone " : " : sortie de la zone ") + z.name,
                                null, z.name));
                    }
                }
            }
        }
        // Plus récentes d'abord
        alerts.sort((a, b) -> ((String) b.get("occurred_at")).compareTo((String) a.get("occurred_at")));
        return alerts;
    }

    private Map<String, Object> alert(DemoVehicle v, String type, DemoSimulation.Point pt, String message,
                                      Integer limit, String zoneName) {
        // Identifiant stable : véhicule + minute + type
        int typeIndex = ALERT_TYPES.indexOf(type);
        int id = v.id * 100_000_000 + (int) ((pt.time.toEpochSecond() / 60) % 10_000_000) * 10 + typeIndex;
        return map("id", id, "vehicle_id", v.id, "vehicle_name", v.name, "type", type, "message", message,
                "occurred_at", ISO.format(pt.time), "latitude", pt.latitude, "longitude", pt.longitude,
                "speed_kmh", pt.speedKmh, "limit_kmh", limit, "zone_name", zoneName,
                "read", readAlerts.contains(id));
    }

    private Reply alerts(Map<String, String> query, ZonedDateTime now) {
        int limit = 100;
        try {
            limit = Math.max(1, Math.min(500, Integer.parseInt(query.getOrDefault("limit", "100"))));
        } catch (NumberFormatException ignored) {
            // limite par défaut
        }
        List<Map<String, Object>> all = computeAlerts(now);
        return ok(all.subList(0, Math.min(limit, all.size())));
    }

    private Reply markRead(String body) {
        int updated = 0;
        try {
            JsonObject o = JsonParser.parseString(body == null || body.isEmpty() ? "{}" : body).getAsJsonObject();
            if (o.has("ids") && o.get("ids").isJsonArray()) {
                for (com.google.gson.JsonElement e : o.getAsJsonArray("ids")) {
                    if (readAlerts.add(e.getAsInt())) {
                        updated++;
                    }
                }
            }
        } catch (RuntimeException e) {
            return error(422, "Corps de requête invalide");
        }
        return ok(map("updated", updated));
    }

    // ------------------------------------------------------------------ moteur

    private Reply engine(DemoVehicle v, boolean stop, ZonedDateTime now) {
        DemoSimulation.Point pt = DemoSimulation.latest(v.imei, now);
        List<Map<String, Object>> log = engineLog.computeIfAbsent(v.id, k -> new ArrayList<>());
        if (stop && pt.speedKmh > 5) {
            String detail = "Véhicule en mouvement (" + Math.round(pt.speedKmh) + " km/h) : coupure refusée "
                    + "(autorisée sous 5 km/h)";
            log.add(0, command(v, "stop", "refused", detail, pt.speedKmh, now));
            return error(409, detail);
        }
        Map<String, Object> entry = command(v, stop ? "stop" : "resume", "simulated",
                "Mode démo : commande enregistrée, rien n'est envoyé", pt.speedKmh, now);
        log.add(0, entry);
        engineStopped.put(v.id, stop);
        return ok(entry);
    }

    private Map<String, Object> command(DemoVehicle v, String cmd, String status, String detail, double speed,
                                        ZonedDateTime now) {
        return map("id", nextCommandId++, "vehicle_id", v.id, "user_email", "demo@gps-tracker.ma",
                "command", cmd, "status", status, "detail", detail, "speed_kmh", speed,
                "created_at", ISO.format(now));
    }

    private Reply engineStatus(DemoVehicle v) {
        List<Map<String, Object>> log = engineLog.getOrDefault(v.id, Collections.emptyList());
        return ok(map("engine_stopped", engineStopped.getOrDefault(v.id, false), "commands", log));
    }

    // ------------------------------------------------------------------ demandes d'ajout de véhicule

    private final List<Map<String, Object>> vehicleRequests = new ArrayList<>();

    private Reply createVehicleRequest(String body, ZonedDateTime now) {
        JsonObject o;
        try {
            o = JsonParser.parseString(body == null ? "" : body).getAsJsonObject();
        } catch (RuntimeException e) {
            return error(422, "Corps de requête invalide");
        }
        String brand = text(o, "brand");
        String model = text(o, "model");
        String plate = text(o, "plate").toUpperCase(java.util.Locale.ROOT);
        if (brand.isEmpty() || model.isEmpty() || plate.isEmpty()
                || brand.length() > 50 || model.length() > 50 || plate.length() > 20) {
            return error(422, "Demande invalide");
        }
        long pending = vehicleRequests.stream().filter(r -> "pending".equals(r.get("status"))).count();
        if (pending >= 5) {
            return error(409, "Vous avez déjà 5 demandes en attente : l'atelier va les traiter");
        }
        Map<String, Object> req = map("id", vehicleRequests.size() + 1, "user_id", USER_ID,
                "user_name", "Client démo", "user_email", "demo@gps-tracker.ma", "brand", brand, "model", model,
                "plate", plate, "status", "pending", "created_at", ISO.format(now), "handled_at", null);
        vehicleRequests.add(req);
        return reply(201, req);
    }

    private static String text(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString().trim() : "";
    }

    // ------------------------------------------------------------------ rapports de kilométrage

    private final Map<String, DemoSimulation.DayStats> pastDays = new HashMap<>();

    private DemoSimulation.DayStats dayStats(DemoVehicle v, LocalDate day, ZonedDateTime now) {
        if (day.isBefore(now.toLocalDate())) {
            // jour passé : ne change plus, gardé en mémoire
            return pastDays.computeIfAbsent(v.imei + day, k ->
                    DemoSimulation.stats(day, DemoSimulation.day(v.imei, day, now.getZone())));
        }
        return DemoSimulation.stats(day, DemoSimulation.history(v.imei, day, now));
    }

    private Reply report(DemoVehicle v, String kind, Map<String, String> query, ZonedDateTime now) {
        java.time.YearMonth current = java.time.YearMonth.from(now);
        if (kind.equals("daily")) {
            java.time.YearMonth month;
            try {
                month = java.time.YearMonth.parse(query.getOrDefault("month", ""));
            } catch (DateTimeParseException e) {
                return error(422, "Mois invalide (format YYYY-MM)");
            }
            if (month.isAfter(current)) {
                return error(422, "Le mois ne peut pas être dans le futur");
            }
            int lastDay = month.equals(current) ? now.getDayOfMonth() : month.lengthOfMonth();
            List<Object> days = new ArrayList<>();
            double total = 0;
            int minutes = 0;
            for (int d = 1; d <= lastDay; d++) {
                DemoSimulation.DayStats s = dayStats(v, month.atDay(d), now);
                days.add(map("date", s.day.toString(), "distance_km", s.distanceKm,
                        "driving_minutes", s.drivingMinutes, "max_speed_kmh", s.maxSpeedKmh));
                total += s.distanceKm;
                minutes += s.drivingMinutes;
            }
            return ok(map("vehicle_id", v.id, "vehicle_name", v.name, "plate", v.plate, "month", month.toString(),
                    "simulated", true, "total_km", Math.round(total * 10) / 10.0,
                    "total_driving_minutes", minutes, "days", days));
        }
        if (kind.equals("monthly")) {
            int year;
            try {
                year = Integer.parseInt(query.getOrDefault("year", ""));
            } catch (NumberFormatException e) {
                return error(422, "Année invalide");
            }
            if (year > current.getYear()) {
                return error(422, "L'année ne peut pas être dans le futur");
            }
            int lastMonth = year < current.getYear() ? 12 : current.getMonthValue();
            List<Object> months = new ArrayList<>();
            double total = 0;
            int minutes = 0;
            for (int m = 1; m <= lastMonth; m++) {
                java.time.YearMonth ym = java.time.YearMonth.of(year, m);
                int lastDay = ym.equals(current) ? now.getDayOfMonth() : ym.lengthOfMonth();
                double km = 0;
                int mins = 0;
                double max = 0;
                for (int d = 1; d <= lastDay; d++) {
                    DemoSimulation.DayStats s = dayStats(v, ym.atDay(d), now);
                    km += s.distanceKm;
                    mins += s.drivingMinutes;
                    max = Math.max(max, s.maxSpeedKmh);
                }
                months.add(map("month", ym.toString(), "distance_km", Math.round(km * 10) / 10.0,
                        "driving_minutes", mins, "max_speed_kmh", max));
                total += km;
                minutes += mins;
            }
            return ok(map("vehicle_id", v.id, "vehicle_name", v.name, "plate", v.plate, "year", year,
                    "simulated", true, "total_km", Math.round(total * 10) / 10.0,
                    "total_driving_minutes", minutes, "months", months));
        }
        return error(404, "Introuvable");
    }

    // ------------------------------------------------------------------ utilitaires JSON

    static Map<String, Object> map(Object... keyValues) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            m.put((String) keyValues[i], keyValues[i + 1]);
        }
        return m;
    }

    private Reply ok(Object value) {
        return reply(200, value);
    }

    private Reply reply(int code, Object value) {
        return new Reply(code, gson.toJson(value));
    }

    private Reply error(int code, String detail) {
        return reply(code, map("detail", detail));
    }
}
