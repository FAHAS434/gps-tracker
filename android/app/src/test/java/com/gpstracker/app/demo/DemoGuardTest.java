package com.gpstracker.app.demo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.gpstracker.app.api.model.AlertItem;
import com.gpstracker.app.api.model.GuardStatus;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.Map;

import org.junit.Test;

/** Mode Garde en démo : activation, déclenchement, journal, alarme SMS. */
public class DemoGuardTest {

    private static final ZoneId TZ = ZoneId.of("Africa/Casablanca");
    private static final ZonedDateTime NIGHT = ZonedDateTime.of(2026, 11, 20, 3, 0, 0, 0, TZ); // vendredi
    private static final Map<String, String> NO_QUERY = Collections.emptyMap();
    private final Gson gson = new Gson();

    private GuardStatus guard(DemoBackend b, String method, String path, String body, ZonedDateTime now) {
        DemoBackend.Reply r = b.handle(method, path, NO_QUERY, body, now);
        assertEquals(r.json, 200, r.code);
        return gson.fromJson(r.json, GuardStatus.class);
    }

    @Test
    public void demoTriggersOneMinuteAfterArmingWhenParked() {
        DemoBackend b = new DemoBackend(NIGHT);
        GuardStatus g = guard(b, "POST", "/vehicles/1/guard", "{\"enabled\":true}", NIGHT);
        assertTrue(g.enabled);
        assertNull(g.triggeredAt);
        assertEquals("armed", g.events.get(0).kind);

        assertNull(guard(b, "GET", "/vehicles/1/guard", "", NIGHT.plusSeconds(30)).triggeredAt);
        g = guard(b, "GET", "/vehicles/1/guard", "", NIGHT.plusSeconds(70));
        assertNotNull(g.triggeredAt);
        assertEquals("triggered", g.lastTrigger().kind);
        assertTrue(g.lastTrigger().detail.startsWith("Démo"));

        // L'alerte apparaît dans la liste des alertes
        AlertItem[] alerts = gson.fromJson(b.handle("GET", "/alerts", NO_QUERY, "", NIGHT.plusSeconds(80)).json,
                AlertItem[].class);
        assertEquals("guard", alerts[0].type);
        assertTrue(alerts[0].message.startsWith("Votre véhicule a démarré !"));

        // Désactivation : journal complet
        g = guard(b, "POST", "/vehicles/1/guard", "{\"enabled\":false}", NIGHT.plusSeconds(90));
        assertFalse(g.enabled);
        assertEquals("disarmed", g.events.get(0).kind);
        assertEquals(3, g.events.size());
    }

    @Test
    public void realDepartureTriggersBeforeDemoDelay() {
        DemoBackend b = new DemoBackend(NIGHT);
        // Activation 10 s avant le départ du matin : c'est le vrai démarrage qui déclenche
        ZonedDateTime departure = null;
        for (DemoSimulation.Point p : DemoSimulation.day("DEMO000000000001", NIGHT.toLocalDate(), TZ)) {
            if (p.ignition) {
                departure = p.time;
                break;
            }
        }
        assertNotNull(departure);
        ZonedDateTime armAt = departure.minusSeconds(40);
        guard(b, "POST", "/vehicles/1/guard", "{\"enabled\":true}", armAt);
        GuardStatus g = guard(b, "GET", "/vehicles/1/guard", "", departure.plusSeconds(50));
        assertEquals("ignition", g.lastTrigger().reason);
        assertFalse(g.lastTrigger().detail.startsWith("Démo"));
    }

    @Test
    public void armRefusedWhileDriving() {
        DemoBackend b = new DemoBackend(NIGHT);
        for (DemoSimulation.Point p : DemoSimulation.day("DEMO000000000001", NIGHT.toLocalDate(), TZ)) {
            if (p.speedKmh > 20) {
                assertEquals(409, b.handle("POST", "/vehicles/1/guard", NO_QUERY, "{\"enabled\":true}", p.time).code);
                return;
            }
        }
    }

    @Test
    public void smsAlarmAndDevices() {
        DemoBackend b = new DemoBackend(NIGHT);
        GuardStatus g = guard(b, "POST", "/vehicles/1/guard/sms-alarm", "{\"enabled\":true}", NIGHT);
        assertTrue(g.smsAlarm);
        assertTrue(g.events.get(0).detail.contains("SOS,A,+212600000001#"));
        assertEquals(204, b.handle("POST", "/devices", NO_QUERY, "{\"token\":\"x\"}", NIGHT).code);
        // Boîtier silencieux : pas de position -> pas d'activation
        b.setAdmin(true);
        assertEquals(404, b.handle("POST", "/vehicles/4/guard", NO_QUERY, "{\"enabled\":true}", NIGHT).code);
    }
}
