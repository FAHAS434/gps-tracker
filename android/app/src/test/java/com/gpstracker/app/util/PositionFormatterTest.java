package com.gpstracker.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.Test;

public class PositionFormatterTest {

    private static final ZoneId UTC = ZoneOffset.UTC;

    @Test
    public void timeFromApiFormats() {
        // Formats renvoyés par FastAPI (avec ou sans microsecondes, Z ou +01:00)
        assertEquals("10:45", PositionFormatter.time("2026-11-28T10:45:25.241610Z", UTC));
        assertEquals("10:45", PositionFormatter.time("2026-11-28T10:45:00Z", UTC));
        assertEquals("09:45", PositionFormatter.time("2026-11-28T10:45:00+01:00", UTC));
    }

    @Test
    public void timeIsConvertedToPhoneZone() {
        assertEquals("11:45", PositionFormatter.time("2026-11-28T10:45:00Z", ZoneOffset.ofHours(1)));
    }

    @Test
    public void invalidTime() {
        assertEquals("--:--", PositionFormatter.time("pas une date", UTC));
        assertEquals("--:--", PositionFormatter.time(null, UTC));
    }

    @Test
    public void speed() {
        assertEquals("42 km/h", PositionFormatter.speed(42.36));
        assertEquals("0 km/h", PositionFormatter.speed(0));
        assertEquals("0 km/h", PositionFormatter.speed(-3));
    }

    @Test
    public void ago() {
        OffsetDateTime now = OffsetDateTime.parse("2026-11-28T12:00:00Z");
        assertEquals("à l'instant", PositionFormatter.ago("2026-11-28T11:59:40Z", now));
        assertEquals("il y a 5 min", PositionFormatter.ago("2026-11-28T11:55:00Z", now));
        assertEquals("il y a 2 h", PositionFormatter.ago("2026-11-28T10:00:00Z", now));
        assertEquals("il y a 3 j", PositionFormatter.ago("2026-11-25T12:00:00Z", now));
        assertEquals("", PositionFormatter.ago(null, now));
    }

    @Test
    public void distanceCasablancaToRabat() {
        // Casablanca -> Rabat : environ 87 km à vol d'oiseau
        double km = PositionFormatter.distanceKm(new double[][]{{33.5731, -7.5898}, {34.0209, -6.8416}});
        assertTrue("distance = " + km, km > 80 && km < 95);
    }

    @Test
    public void distanceOfEmptyOrSinglePoint() {
        assertEquals(0.0, PositionFormatter.distanceKm(new double[0][]), 0.0);
        assertEquals(0.0, PositionFormatter.distanceKm(new double[][]{{33.5, -7.5}}), 0.0);
    }

    @Test
    public void distanceText() {
        assertEquals("12,3 km", PositionFormatter.distance(12.345));
    }
}
