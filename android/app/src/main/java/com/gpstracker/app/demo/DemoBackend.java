package com.gpstracker.app.demo;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.gpstracker.app.util.StatsMath;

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
        String name;
        String brand;
        String model;
        String plate;
        String imei;
        int userId;
        Integer speedLimit;
        boolean supportsListen;
        Double fuelL100;
        Double fuelPrice;

        DemoVehicle(int id, String brand, String model, String plate, String imei, int userId, Integer speedLimit) {
            this.id = id;
            this.brand = brand;
            this.model = model;
            this.name = brand + " " + model;
            this.plate = plate;
            this.imei = imei;
            this.userId = userId;
            this.speedLimit = speedLimit;
        }
    }

    static final class DemoUser {
        final int id;
        String name;
        String email;
        String phone;
        final String role;

        DemoUser(int id, String name, String email, String phone, String role) {
            this.id = id;
            this.name = name;
            this.email = email;
            this.phone = phone;
            this.role = role;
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

    public static final int CLIENT_ID = 1;   // "Client démo"
    public static final int ADMIN_ID = 2;    // "Admin démo"
    /** Boîtier "installé mais qui n'émet pas" : pour tester la carte de la flotte. */
    static final String SILENT_IMEI = "DEMO000000000004";

    private final List<DemoVehicle> vehicles = new ArrayList<>();
    private final List<DemoUser> users = new ArrayList<>();
    private boolean admin;

    private static final List<String> ALERT_TYPES =
            Arrays.asList("ignition_on", "overspeed", "power_cut", "geofence_enter", "geofence_exit", "guard");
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
        users.add(new DemoUser(CLIENT_ID, "Client démo", "demo@gps-tracker.ma", "+212 600 000 001", "client"));
        users.add(new DemoUser(ADMIN_ID, "Admin démo", "admin.demo@gps-tracker.ma", null, "admin"));
        users.add(new DemoUser(3, "Société Atlas", "atlas@exemple.ma", "+212 522 00 00 00", "client"));
        vehicles.add(new DemoVehicle(1, "Dacia", "Logan", "12345-A-1", "DEMO000000000001", CLIENT_ID, 50));
        vehicles.add(new DemoVehicle(2, "Renault", "Kangoo", "23456-B-1", "DEMO000000000002", CLIENT_ID, 80));
        vehicles.add(new DemoVehicle(3, "Peugeot", "208", "34567-D-6", "DEMO000000000003", CLIENT_ID, null));
        vehicles.add(new DemoVehicle(4, "Fiat", "Doblo", "45678-H-6", SILENT_IMEI, 3, null));
        // Écoute à distance : seul le boîtier de la Dacia la supporte
        vehicles.get(0).supportsListen = true;
        // Consommation estimée réglée sur la Dacia et le Kangoo (la 208 : à régler)
        vehicles.get(0).fuelL100 = 6.5;
        vehicles.get(0).fuelPrice = 13.2;
        vehicles.get(1).fuelL100 = 7.8;
        vehicles.get(1).fuelPrice = 13.2;
        // Zone de démonstration : le "domicile" de la Dacia (alertes de sortie le matin, d'entrée le soir)
        double[] home = DemoSimulation.home(vehicles.get(0).imei);
        zones.add(new DemoZone(nextZoneId++, 1, "Maison", home[0], home[1], 300, now.minusDays(2)));
    }

    // ------------------------------------------------------------------ rôle

    /** Mode démo "Admin démo" (true) ou "Client démo" (false). */
    public synchronized void setAdmin(boolean admin) {
        this.admin = admin;
    }

    private int currentUserId() {
        return admin ? ADMIN_ID : CLIENT_ID;
    }

    private boolean visible(DemoVehicle v) {
        return admin || v.userId == currentUserId();
    }

    private List<DemoVehicle> visibleVehicles() {
        List<DemoVehicle> list = new ArrayList<>();
        for (DemoVehicle v : vehicles) {
            if (visible(v)) {
                list.add(v);
            }
        }
        return list;
    }

    private DemoUser user(int id) {
        for (DemoUser u : users) {
            if (u.id == id) {
                return u;
            }
        }
        return null;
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
                return ok(userJson(user(currentUserId())));
            }
            // ---- espace admin
            // Uniquement : /users..., /fleet/..., POST /vehicles, PATCH /vehicles/{id},
            // POST /vehicle-requests/{id}/done (les zones, le moteur... restent des routes client)
            boolean adminPath = p[0].equals("users") || p[0].equals("fleet")
                    || (p[0].equals("vehicles") && method.equals("POST") && p.length == 1)
                    || (p[0].equals("vehicles") && method.equals("PATCH") && p.length == 2)
                    || (p[0].equals("vehicle-requests") && p.length == 3);
            if (adminPath) {
                Reply adminReply = adminRoute(method, p, query, body, now);
                if (adminReply != null) {
                    return adminReply;
                }
            }
            if (is(method, "POST", p, "auth", "change-password")) {
                return error(409, "Indisponible en mode démo");
            }
            if (method.equals("POST") && p[0].equals("devices")) {
                return new Reply(204, ""); // démo : pas de notifications push
            }
            if (is(method, "GET", p, "vehicles")) {
                List<Object> list = new ArrayList<>();
                for (DemoVehicle v : visibleVehicles()) {
                    list.add(vehicleJson(v));
                }
                return ok(list);
            }
            if (is(method, "POST", p, "vehicle-requests")) {
                return createVehicleRequest(body, now);
            }
            if (is(method, "GET", p, "vehicle-requests")) {
                String status = query.get("status");
                List<Object> list = new ArrayList<>();
                for (Map<String, Object> r : vehicleRequests) {
                    boolean mine = admin || r.get("user_id").equals(currentUserId());
                    if (mine && (status == null || status.equals(r.get("status")))) {
                        list.add(0, r); // plus récentes d'abord
                    }
                }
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
                if (SILENT_IMEI.equals(v.imei) && (action.equals("position") || action.equals("history")
                        || action.equals("status") || action.equals("trips") || action.equals("speed")
                        || action.equals("mileage") || (action.equals("guard") && method.equals("POST")
                        && p.length == 3))) {
                    return error(404, "Aucune position reçue de ce traceur pour l'instant");
                }
                if (action.equals("guard") && p.length == 4 && p[3].equals("sms-alarm") && method.equals("POST")) {
                    return smsAlarm(v, body, now);
                }
                switch (method + " " + action) {
                    case "GET guard":
                        return ok(guardJson(v, now));
                    case "POST guard":
                        return setGuard(v, body, now);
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
                    case "GET status":
                        return status(v, now);
                    case "GET trips":
                        return trips(v, query.get("date"), now);
                    case "GET reports":
                        return report(v, p.length >= 4 ? p[3] : "", query, now);
                    case "GET listen":
                        return listenInfo(v);
                    case "POST listen":
                        return listen(v, body, now);
                    case "GET speed":
                        return speed(v, query.get("date"), now);
                    case "GET mileage":
                        return mileage(v, now);
                    case "PUT fuel":
                        return setFuel(v, body);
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

    /** Véhicule visible par l'utilisateur courant (sinon null = 404). */
    DemoVehicle vehicle(int id) {
        for (DemoVehicle v : vehicles) {
            if (v.id == id && visible(v)) {
                return v;
            }
        }
        return null;
    }

    private Map<String, Object> vehicleJson(DemoVehicle v) {
        return map("id", v.id, "name", v.name, "brand", v.brand, "model", v.model, "plate", v.plate,
                "imei", v.imei, "user_id", v.userId, "speed_limit_kmh", v.speedLimit,
                "supports_listen", v.supportsListen, "fuel_consumption_l100", v.fuelL100,
                "fuel_price_dh", v.fuelPrice);
    }

    private Map<String, Object> positionJson(DemoVehicle v, DemoSimulation.Point pt, boolean withVehicle) {
        Map<String, Object> m = map("timestamp", ISO.format(pt.time), "latitude", pt.latitude,
                "longitude", pt.longitude, "speed_kmh", pt.speedKmh, "course", pt.course,
                "moving", pt.moving, "ignition", pt.ignition);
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
        for (DemoVehicle v : visibleVehicles()) {
            if (SILENT_IMEI.equals(v.imei)) {
                continue; // boîtier qui n'émet pas : aucune alerte
            }
            List<DemoSimulation.Point> points = new ArrayList<>(
                    DemoSimulation.day(v.imei, now.toLocalDate().minusDays(1), now.getZone()));
            points.addAll(DemoSimulation.history(v.imei, now.toLocalDate(), now));
            List<DemoZone> vehicleZones = new ArrayList<>();
            for (DemoZone z : zones) {
                if (z.vehicleId == v.id) {
                    vehicleZones.add(z);
                }
            }
            boolean ignition = points.get(0).ignition;
            boolean overspeed = false;
            Map<Integer, Boolean> inside = new HashMap<>();

            for (DemoSimulation.Point pt : points) {
                if (pt.ignition && !ignition) {
                    alerts.add(alert(v, "ignition_on", pt, v.name + " : contact allumé", null, null));
                }
                ignition = pt.ignition;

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
        // Mode Garde : déclenchements
        for (DemoVehicle v : visibleVehicles()) {
            DemoGuard g = guards.get(v.id);
            if (g != null) {
                evaluateGuard(v, g, now);
                alerts.addAll(g.alerts);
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
        long pending = vehicleRequests.stream().filter(r -> "pending".equals(r.get("status"))
                && r.get("user_id").equals(currentUserId())).count();
        if (pending >= 5) {
            return error(409, "Vous avez déjà 5 demandes en attente : l'atelier va les traiter");
        }
        DemoUser me = user(currentUserId());
        Map<String, Object> req = map("id", vehicleRequests.size() + 1, "user_id", me.id,
                "user_name", me.name, "user_email", me.email, "brand", brand, "model", model,
                "plate", plate, "status", "pending", "created_at", ISO.format(now), "handled_at", null);
        vehicleRequests.add(req);
        return reply(201, req);
    }

    private static String text(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString().trim() : "";
    }

    // ------------------------------------------------------------------ écran véhicule

    private Map<String, Object> place(DemoSimulation.Point p) {
        return map("latitude", p.latitude, "longitude", p.longitude, "time", ISO.format(p.time),
                "address", DemoRoads.address(p.latitude, p.longitude));
    }

    /** Trajets du jour + résumé (comme GET /vehicles/{id}/trips du serveur). */
    private Reply trips(DemoVehicle v, String dateText, ZonedDateTime now) {
        LocalDate day;
        try {
            day = LocalDate.parse(dateText == null ? "" : dateText);
        } catch (DateTimeParseException e) {
            return error(422, "Date invalide (format YYYY-MM-DD)");
        }
        if (day.isAfter(now.toLocalDate())) {
            return error(422, "La date ne peut pas être dans le futur");
        }
        List<DemoSimulation.Point> points = DemoSimulation.history(v.imei, day, now);
        List<DemoTrips.Trip> found = DemoTrips.detect(points);
        DemoSimulation.DayStats stats = DemoSimulation.stats(day, points);
        List<Object> list = new ArrayList<>();
        for (DemoTrips.Trip t : found) {
            list.add(map("start", place(t.start), "end", place(t.end), "distance_km", t.distanceKm,
                    "duration_minutes", t.durationMinutes, "max_speed_kmh", t.maxSpeedKmh, "ongoing", t.ongoing));
        }
        return ok(map("vehicle_id", v.id, "date", day.toString(), "simulated", true,
                "summary", map("distance_km", stats.distanceKm, "driving_minutes", stats.drivingMinutes,
                        "max_speed_kmh", stats.maxSpeedKmh, "stops", Math.max(0, found.size() - 1),
                        "trips", found.size()),
                "trips", list));
    }

    /** Panneaux "Maintenant" et "Boîtier" (comme GET /vehicles/{id}/status du serveur). */
    private Reply status(DemoVehicle v, ZonedDateTime now) {
        DemoSimulation.Point pt = DemoSimulation.latest(v.imei, now);
        String stoppedSince = null;
        boolean over24h = false;
        if (!pt.moving) {
            List<DemoSimulation.Point> points = new ArrayList<>(
                    DemoSimulation.day(v.imei, now.toLocalDate().minusDays(1), now.getZone()));
            points.addAll(DemoSimulation.history(v.imei, now.toLocalDate(), now));
            for (int i = points.size() - 1; i > 0; i--) {
                if (points.get(i - 1).moving) {
                    stoppedSince = ISO.format(points.get(i).time);
                    break;
                }
            }
            if (stoppedSince == null) {
                over24h = true;
                stoppedSince = ISO.format(points.get(0).time);
            }
        }
        Map<String, Object> device = map("online", true, "last_communication", ISO.format(now.minusSeconds(12)),
                "external_voltage", pt.ignition ? 13.9 : 12.6, "battery_voltage", 4.1, "battery_level", 96,
                "satellites", pt.moving ? 10 : 8, "gsm_signal", 4);
        return ok(map("vehicle_id", v.id, "simulated", true, "timestamp", ISO.format(pt.time),
                "latitude", pt.latitude, "longitude", pt.longitude,
                "address", DemoRoads.address(pt.latitude, pt.longitude), "speed_kmh", pt.speedKmh,
                "course", pt.course, "moving", pt.moving, "ignition", pt.ignition,
                "stopped_since", stoppedSince, "stopped_more_than_24h", over24h, "device", device));
    }

    // ------------------------------------------------------------------ espace admin

    private Map<String, Object> userJson(DemoUser u) {
        return map("id", u.id, "name", u.name, "email", u.email, "role", u.role, "phone", u.phone);
    }

    /** Routes admin. null = pas une route admin (on continue le routage normal). */
    private Reply adminRoute(String method, String[] p, Map<String, String> query, String body, ZonedDateTime now) {
        if (is(method, "GET", p, "fleet", "positions")) {
            return fleet(now); // client : ses véhicules ; admin : tous (comme le vrai serveur)
        }
        if (!admin) {
            return error(403, "Action réservée aux administrateurs");
        }
        if (is(method, "GET", p, "users")) {
            List<Object> list = new ArrayList<>();
            for (DemoUser u : users) {
                if (query.get("role") == null || query.get("role").equals(u.role)) {
                    list.add(userJson(u));
                }
            }
            return ok(list);
        }
        if (is(method, "POST", p, "users")) {
            return saveUser(null, body);
        }
        if (method.equals("PATCH") && p.length == 2 && p[0].equals("users")) {
            DemoUser u = user(Integer.parseInt(p[1]));
            return u == null ? error(404, "Utilisateur introuvable") : saveUser(u, body);
        }
        if (is(method, "POST", p, "vehicles")) {
            return saveVehicle(null, body);
        }
        if (method.equals("PATCH") && p.length == 2 && p[0].equals("vehicles")) {
            DemoVehicle v = vehicle(Integer.parseInt(p[1]));
            return v == null ? error(404, "Véhicule introuvable") : saveVehicle(v, body);
        }
        if (method.equals("POST") && p.length == 3 && p[0].equals("vehicle-requests") && p[2].equals("done")) {
            int id = Integer.parseInt(p[1]);
            for (Map<String, Object> r : vehicleRequests) {
                if (r.get("id").equals(id)) {
                    r.put("status", "done");
                    r.put("handled_at", ISO.format(now));
                    return ok(r);
                }
            }
            return error(404, "Demande introuvable");
        }
        return null;
    }

    private Reply fleet(ZonedDateTime now) {
        List<Object> list = new ArrayList<>();
        {
            for (DemoVehicle v : visibleVehicles()) {
                Map<String, Object> item = map("vehicle_id", v.id, "name", v.name, "plate", v.plate, "imei", v.imei,
                        "user_id", v.userId, "owner_name", user(v.userId).name);
                if (SILENT_IMEI.equals(v.imei)) {
                    item.put("status", "no_position");
                    item.put("detail", "Aucune position reçue de ce traceur pour l'instant");
                } else {
                    DemoSimulation.Point pt = DemoSimulation.latest(v.imei, now);
                    item.put("status", "online");
                    item.put("latitude", pt.latitude);
                    item.put("longitude", pt.longitude);
                    item.put("speed_kmh", pt.speedKmh);
                    item.put("moving", pt.moving);
                    item.put("timestamp", ISO.format(pt.time));
                    item.put("minutes_ago", 0);
                }
                list.add(item);
            }
            return ok(list);
        }
    }

    private Reply saveUser(DemoUser existing, String body) {
        JsonObject o = parse(body);
        if (o == null) {
            return error(422, "Corps de requête invalide");
        }
        String name = o.has("name") ? text(o, "name") : existing.name;
        String email = (o.has("email") ? text(o, "email") : existing.email).toLowerCase(java.util.Locale.ROOT);
        String phone = o.has("phone") ? text(o, "phone") : existing == null ? "" : existing.phone;
        String password = text(o, "password");
        if (name.isEmpty() || !email.matches("^[^@\\s]+@[^@\\s]+\\.[A-Za-z]{2,}$")) {
            return error(422, "Nom ou email invalide");
        }
        if (phone != null && !phone.isEmpty() && !phone.matches("^\\+?[0-9][0-9 .-]{5,19}$")) {
            return error(422, "Téléphone invalide");
        }
        if ((existing == null || !password.isEmpty()) && password.length() < 8) {
            return error(422, "Mot de passe : 8 caractères minimum");
        }
        for (DemoUser u : users) {
            if (u != existing && u.email.equals(email)) {
                return error(409, "Cet email est déjà utilisé");
            }
        }
        DemoUser u = existing;
        if (u == null) {
            u = new DemoUser(users.size() + 1, name, email, null, "client");
            users.add(u);
        }
        u.name = name;
        u.email = email;
        u.phone = phone == null || phone.isEmpty() ? null : phone;
        return reply(existing == null ? 201 : 200, userJson(u));
    }

    private Reply saveVehicle(DemoVehicle existing, String body) {
        JsonObject o = parse(body);
        if (o == null) {
            return error(422, "Corps de requête invalide");
        }
        String plate = o.has("plate") ? text(o, "plate") : existing.plate;
        String imei = o.has("imei") ? text(o, "imei") : existing.imei;
        int userId = o.has("user_id") ? o.get("user_id").getAsInt() : existing.userId;
        String name = o.has("name") ? text(o, "name") : existing.name;
        if (name.isEmpty() || plate.isEmpty() || !imei.matches("^[A-Za-z0-9]{1,20}$")) {
            return error(422, "Véhicule invalide");
        }
        DemoUser owner = user(userId);
        if (owner == null || !"client".equals(owner.role)) {
            return error(422, "Client introuvable");
        }
        for (DemoVehicle v : vehicles) {
            if (v != existing && (v.plate.equalsIgnoreCase(plate) || v.imei.equals(imei))) {
                return error(409, "Plaque ou IMEI déjà utilisé par un autre véhicule");
            }
        }
        DemoVehicle v = existing;
        if (v == null) {
            v = new DemoVehicle(vehicles.size() + 1, "", "", plate, imei, userId, null);
            vehicles.add(v);
        }
        v.name = name;
        v.plate = plate;
        v.imei = imei;
        v.userId = userId;
        if (o.has("brand")) {
            v.brand = text(o, "brand");
        }
        if (o.has("model")) {
            v.model = text(o, "model");
        }
        if (o.has("speed_limit_kmh")) {
            v.speedLimit = o.get("speed_limit_kmh").isJsonNull() ? null : o.get("speed_limit_kmh").getAsInt();
        }
        if (o.has("supports_listen") && !o.get("supports_listen").isJsonNull()) {
            v.supportsListen = o.get("supports_listen").getAsBoolean();
        }
        return reply(existing == null ? 201 : 200, vehicleJson(v));
    }

    private static JsonObject parse(String body) {
        try {
            return JsonParser.parseString(body == null || body.isEmpty() ? "{}" : body).getAsJsonObject();
        } catch (RuntimeException e) {
            return null;
        }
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
                        "driving_minutes", s.drivingMinutes, "max_speed_kmh", s.maxSpeedKmh,
                        "fuel_liters", StatsMath.liters(s.distanceKm, v.fuelL100),
                        "fuel_cost_dh", StatsMath.cost(s.distanceKm, v.fuelL100, v.fuelPrice)));
                total += s.distanceKm;
                minutes += s.drivingMinutes;
            }
            return ok(map("vehicle_id", v.id, "vehicle_name", v.name, "plate", v.plate, "month", month.toString(),
                    "simulated", true, "total_km", Math.round(total * 10) / 10.0,
                    "total_driving_minutes", minutes,
                    "total_fuel_liters", StatsMath.liters(total, v.fuelL100),
                    "total_fuel_cost_dh", StatsMath.cost(total, v.fuelL100, v.fuelPrice), "days", days));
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
                        "driving_minutes", mins, "max_speed_kmh", max,
                        "fuel_liters", StatsMath.liters(km, v.fuelL100),
                        "fuel_cost_dh", StatsMath.cost(km, v.fuelL100, v.fuelPrice)));
                total += km;
                minutes += mins;
            }
            return ok(map("vehicle_id", v.id, "vehicle_name", v.name, "plate", v.plate, "year", year,
                    "simulated", true, "total_km", Math.round(total * 10) / 10.0,
                    "total_driving_minutes", minutes,
                    "total_fuel_liters", StatsMath.liters(total, v.fuelL100),
                    "total_fuel_cost_dh", StatsMath.cost(total, v.fuelL100, v.fuelPrice), "months", months));
        }
        return error(404, "Introuvable");
    }

    // ------------------------------------------------------------------ écoute à distance

    static final String CONSENT_TEXT = "J'atteste être le propriétaire (ou l'utilisateur légitime) de ce véhicule. "
            + "Je m'engage à n'utiliser l'écoute à distance que dans le respect de la loi, notamment de la loi "
            + "marocaine n° 09-08 relative à la protection des données personnelles et des règles sur la vie "
            + "privée : écouter une personne à son insu peut constituer une infraction. J'informerai les "
            + "conducteurs et passagers de cette fonction. Chaque utilisation est enregistrée (date, compte, "
            + "numéro appelé).";

    private boolean listenConsent;
    private final Map<Integer, List<Map<String, Object>>> listenLog = new HashMap<>();
    private int nextListenId = 1;

    private Reply listenInfo(DemoVehicle v) {
        boolean owner = v.userId == currentUserId();
        DemoUser u = user(currentUserId());
        List<Map<String, Object>> log = listenLog.getOrDefault(v.id, Collections.emptyList());
        return ok(map("supported", v.supportsListen, "allowed", v.supportsListen && owner,
                "consent_given", listenConsent && owner, "consent_text", CONSENT_TEXT,
                "consent_version", "2026-11", "phone", owner ? u.phone : null,
                "commands", owner ? log : Collections.emptyList()));
    }

    private Reply listen(DemoVehicle v, String body, ZonedDateTime now) {
        if (v.userId != currentUserId()) {
            return error(403, "Seul le propriétaire du véhicule peut utiliser l'écoute");
        }
        if (!v.supportsListen) {
            return error(409, "Le boîtier de ce véhicule ne supporte pas l'écoute à distance");
        }
        JsonObject o = parse(body);
        if (o == null) {
            return error(422, "Corps de requête invalide");
        }
        if (!listenConsent) {
            if (!o.has("consent") || o.get("consent").isJsonNull() || !o.get("consent").getAsBoolean()) {
                return error(428, "Vous devez accepter les conditions d'utilisation de l'écoute");
            }
            listenConsent = true;
        }
        DemoUser u = user(currentUserId());
        String phone = text(o, "phone");
        if (!phone.isEmpty()) {
            if (!phone.matches("^\\+?[0-9][0-9 .-]{5,19}$")) {
                return error(422, "Numéro de téléphone invalide");
            }
            u.phone = phone;
        }
        if (u.phone == null || u.phone.isEmpty()) {
            return error(422, "Indiquez le numéro de téléphone que le boîtier doit appeler");
        }
        Map<String, Object> entry = map("id", nextListenId++, "vehicle_id", v.id, "user_email", u.email,
                "phone", u.phone, "status", "simulated",
                "detail", "Mode démo : demande enregistrée, aucun appel ne sera passé",
                "created_at", ISO.format(now));
        listenLog.computeIfAbsent(v.id, k -> new ArrayList<>()).add(0, entry);
        return ok(entry);
    }

    // ------------------------------------------------------------------ vitesse, bilan, consommation

    private Reply speed(DemoVehicle v, String dateText, ZonedDateTime now) {
        LocalDate day;
        try {
            day = LocalDate.parse(dateText == null ? "" : dateText);
        } catch (DateTimeParseException e) {
            return error(422, "Date invalide (format YYYY-MM-DD)");
        }
        if (day.isAfter(now.toLocalDate())) {
            return error(422, "La date ne peut pas être dans le futur");
        }
        List<DemoSimulation.Point> points = DemoSimulation.history(v.imei, day, now);
        // Courbe : la vitesse MAX de chaque tranche de 2 minutes (comme le serveur)
        Map<Integer, DemoSimulation.Point> buckets = new java.util.TreeMap<>();
        DemoSimulation.Point top = null;
        for (DemoSimulation.Point pt : points) {
            int key = (pt.time.getHour() * 60 + pt.time.getMinute()) / 2;
            DemoSimulation.Point best = buckets.get(key);
            if (best == null || pt.speedKmh > best.speedKmh) {
                buckets.put(key, pt);
            }
            if (top == null || pt.speedKmh > top.speedKmh) {
                top = pt;
            }
        }
        List<Object> curve = new ArrayList<>();
        for (DemoSimulation.Point pt : buckets.values()) {
            curve.add(map("time", ISO.format(pt.time), "speed_kmh", Math.round(pt.speedKmh * 10) / 10.0));
        }
        // Dépassements : points consécutifs au-dessus de la limite
        List<Object> overs = new ArrayList<>();
        if (v.speedLimit != null) {
            List<DemoSimulation.Point> episode = new ArrayList<>();
            for (int i = 0; i <= points.size(); i++) {
                DemoSimulation.Point pt = i < points.size() ? points.get(i) : null;
                if (pt != null && pt.speedKmh > v.speedLimit) {
                    episode.add(pt);
                    continue;
                }
                if (!episode.isEmpty()) {
                    double max = 0;
                    for (DemoSimulation.Point e : episode) {
                        max = Math.max(max, e.speedKmh);
                    }
                    ZonedDateTime start = episode.get(0).time;
                    ZonedDateTime end = episode.get(episode.size() - 1).time;
                    long minutes = Math.max(1, Math.round(java.time.Duration.between(start, end).getSeconds() / 60.0));
                    overs.add(map("start", ISO.format(start), "end", ISO.format(end),
                            "max_speed_kmh", Math.round(max * 10) / 10.0, "duration_minutes", minutes));
                    episode.clear();
                }
            }
        }
        boolean hasTop = top != null && top.speedKmh > 0;
        return ok(map("vehicle_id", v.id, "date", day.toString(), "simulated", true,
                "speed_limit_kmh", v.speedLimit,
                "max_speed_kmh", top == null ? 0.0 : Math.round(top.speedKmh * 10) / 10.0,
                "max_speed_at", hasTop ? ISO.format(top.time) : null,
                "points", curve, "overspeeds", overs));
    }

    private double km(DemoVehicle v, LocalDate from, LocalDate to, ZonedDateTime now) {
        double total = 0;
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            total += dayStats(v, d, now).distanceKm;
        }
        return Math.round(total * 10) / 10.0;
    }

    private Reply mileage(DemoVehicle v, ZonedDateTime now) {
        String[] names = {"day", "week", "month"};
        LocalDate[][] bounds = StatsMath.periods(now.toLocalDate());
        List<Object> periods = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            LocalDate[] b = bounds[i];
            double current = km(v, b[0], b[1], now);
            double previous = km(v, b[2], b[3], now);
            periods.add(map("period", names[i], "start", b[0].toString(), "end", b[1].toString(),
                    "distance_km", current, "previous_start", b[2].toString(), "previous_end", b[3].toString(),
                    "previous_km", previous, "change_km", Math.round((current - previous) * 10) / 10.0,
                    "change_percent", previous > 0 ? (double) Math.round((current - previous) / previous * 100) : null,
                    "fuel_liters", StatsMath.liters(current, v.fuelL100),
                    "fuel_cost_dh", StatsMath.cost(current, v.fuelL100, v.fuelPrice),
                    "previous_fuel_cost_dh", StatsMath.cost(previous, v.fuelL100, v.fuelPrice)));
        }
        return ok(map("vehicle_id", v.id, "simulated", true, "fuel_consumption_l100", v.fuelL100,
                "fuel_price_dh", v.fuelPrice, "periods", periods));
    }

    private Reply setFuel(DemoVehicle v, String body) {
        JsonObject o = parse(body);
        if (o == null) {
            return error(422, "Corps de requête invalide");
        }
        Double l100 = number(o, "fuel_consumption_l100");
        Double price = number(o, "fuel_price_dh");
        if ((l100 != null && (l100 < 1 || l100 > 60)) || (price != null && (price < 1 || price > 100))) {
            return error(422, "Consommation : 1 à 60 L/100 km ; prix : 1 à 100 DH");
        }
        v.fuelL100 = l100;
        v.fuelPrice = price;
        return ok(vehicleJson(v));
    }

    private static Double number(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsDouble() : null;
    }

    // ------------------------------------------------------------------ Mode Garde

    static final class DemoGuard {
        boolean enabled;
        ZonedDateTime since;
        double latitude;
        double longitude;
        ZonedDateTime triggeredAt;
        boolean sms;
        final List<Map<String, Object>> events = new ArrayList<>();
        final List<Map<String, Object>> alerts = new ArrayList<>();
    }

    /** Démo : si le véhicule reste garé, un démarrage est simulé 1 min après l'activation. */
    static final long DEMO_TRIGGER_SECONDS = 60;
    private final Map<Integer, DemoGuard> guards = new HashMap<>();
    private int nextGuardEventId = 1;

    private DemoGuard guardOf(DemoVehicle v) {
        return guards.computeIfAbsent(v.id, k -> new DemoGuard());
    }

    private void guardEvent(DemoGuard g, String kind, String reason, String detail, DemoSimulation.Point pt,
                            Double distance, ZonedDateTime at) {
        Map<String, Object> e = map("id", nextGuardEventId++, "kind", kind, "reason", reason, "detail", detail,
                "user_email", user(currentUserId()).email, "created_at", ISO.format(at));
        if (pt != null) {
            e.put("latitude", pt.latitude);
            e.put("longitude", pt.longitude);
            e.put("speed_kmh", pt.speedKmh);
        }
        if (distance != null) {
            e.put("distance_m", (double) Math.round(distance));
        }
        g.events.add(0, e);
    }

    /** Contact allumé OU déplacement > 100 m depuis l'activation : une alerte par activation. */
    private void evaluateGuard(DemoVehicle v, DemoGuard g, ZonedDateTime now) {
        if (!g.enabled || g.triggeredAt != null) {
            return;
        }
        List<DemoSimulation.Point> points = new ArrayList<>();
        if (g.since.toLocalDate().isBefore(now.toLocalDate())) {
            points.addAll(DemoSimulation.day(v.imei, g.since.toLocalDate(), now.getZone()));
        }
        points.addAll(DemoSimulation.history(v.imei, now.toLocalDate(), now));
        for (DemoSimulation.Point pt : points) {
            if (!pt.time.isAfter(g.since)) {
                continue;
            }
            double dist = DemoSimulation.distanceKm(g.latitude, g.longitude, pt.latitude, pt.longitude) * 1000;
            if (pt.ignition || dist > 100) {
                triggerGuard(v, g, pt, pt.ignition ? "ignition" : "movement", dist, pt.time, null);
                return;
            }
        }
        if (!now.isBefore(g.since.plusSeconds(DEMO_TRIGGER_SECONDS))) {
            triggerGuard(v, g, DemoSimulation.latest(v.imei, now), "ignition", 0, now,
                    "Démo : démarrage simulé 1 min après l'activation (aucune notification push en démo)");
        }
    }

    private void triggerGuard(DemoVehicle v, DemoGuard g, DemoSimulation.Point pt, String reason, double dist,
                              ZonedDateTime at, String detail) {
        g.triggeredAt = at;
        String why = reason.equals("ignition") ? "contact allumé" : "déplacé de " + Math.round(dist) + " m";
        String text = "Votre véhicule a démarré ! " + v.name + " (" + v.plate + ") : " + why;
        guardEvent(g, "triggered", reason, detail != null ? detail : "Mode démo : aucune notification push",
                pt, dist, at);
        Map<String, Object> a = alert(v, "guard", pt, text, null, null);
        a.put("occurred_at", ISO.format(at));
        g.alerts.add(a);
    }

    private Map<String, Object> guardJson(DemoVehicle v, ZonedDateTime now) {
        DemoGuard g = guardOf(v);
        evaluateGuard(v, g, now);
        return map("vehicle_id", v.id, "enabled", g.enabled, "since", g.since == null ? null : ISO.format(g.since),
                "latitude", g.enabled ? g.latitude : null, "longitude", g.enabled ? g.longitude : null,
                "triggered_at", g.triggeredAt == null ? null : ISO.format(g.triggeredAt), "distance_m", 100.0,
                "sms_alarm", g.sms, "push_configured", false, "simulated", true, "events", g.events);
    }

    private Reply setGuard(DemoVehicle v, String body, ZonedDateTime now) {
        JsonObject o = parse(body);
        if (o == null || !o.has("enabled")) {
            return error(422, "Corps de requête invalide");
        }
        DemoGuard g = guardOf(v);
        if (o.get("enabled").getAsBoolean()) {
            DemoSimulation.Point pt = DemoSimulation.latest(v.imei, now);
            if (pt.ignition || pt.speedKmh > 5) {
                return error(409, "Le véhicule a le contact allumé ou roule : garez-le et coupez le contact "
                        + "avant d'activer le Mode Garde");
            }
            g.enabled = true;
            g.since = now;
            g.latitude = pt.latitude;
            g.longitude = pt.longitude;
            g.triggeredAt = null;
            guardEvent(g, "armed", null, "Point de garde enregistré (alerte au-delà de 100 m ou si le contact "
                    + "s'allume)", pt, null, now);
        } else {
            g.enabled = false;
            g.triggeredAt = null;
            guardEvent(g, "disarmed", null, null, null, null, now);
        }
        return ok(guardJson(v, now));
    }

    private Reply smsAlarm(DemoVehicle v, String body, ZonedDateTime now) {
        JsonObject o = parse(body);
        if (o == null || !o.has("enabled")) {
            return error(422, "Corps de requête invalide");
        }
        boolean on = o.get("enabled").getAsBoolean();
        DemoUser owner = user(v.userId);
        if (on && (owner == null || owner.phone == null)) {
            return error(422, "Le client n'a pas de numéro de téléphone : ajoutez-le d'abord");
        }
        DemoGuard g = guardOf(v);
        g.sms = on;
        String phone = owner == null || owner.phone == null ? "" : owner.phone.replaceAll("[^0-9+]", "");
        guardEvent(g, on ? "sms_on" : "sms_off", null, "Mode démo : rien n'est envoyé au boîtier ("
                + (on ? "SOS,A," + phone + "# puis ACCALM,ON,1#" : "ACCALM,OFF#") + ")", null, null, now);
        return ok(guardJson(v, now));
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
