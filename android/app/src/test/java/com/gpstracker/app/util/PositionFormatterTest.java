package com.gpstracker.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Locale;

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
    public void timeUsesLatinDigitsEvenInArabic() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("ar"));
            assertEquals("10:45", PositionFormatter.time("2026-11-28T10:45:00Z", UTC));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    public void dateTime() {
        assertEquals("28/11 10:45", PositionFormatter.dateTime("2026-11-28T10:45:25.241Z", UTC));
        assertEquals("01/12 00:15", PositionFormatter.dateTime("2026-11-30T23:15:00Z", ZoneOffset.ofHours(1)));
        assertEquals("", PositionFormatter.dateTime(null, UTC));
    }

    @Test
    public void invalidTime() {
        assertEquals("--:--", PositionFormatter.time("pas une date", UTC));
        assertEquals("--:--", PositionFormatter.time(null, UTC));
    }

    @Test
    public void speedRounded() {
        assertEquals(42, PositionFormatter.speedRounded(42.36));
        assertEquals(43, PositionFormatter.speedRounded(42.6));
        assertEquals(0, PositionFormatter.speedRounded(0));
        assertEquals(0, PositionFormatter.speedRounded(-3));
    }

    @Test
    public void minutesAgo() {
        OffsetDateTime now = OffsetDateTime.parse("2026-11-28T12:00:00Z");
        assertEquals(0, PositionFormatter.minutesAgo("2026-11-28T11:59:40Z", now));
        assertEquals(5, PositionFormatter.minutesAgo("2026-11-28T11:55:00Z", now));
        assertEquals(120, PositionFormatter.minutesAgo("2026-11-28T10:00:00Z", now));
        assertEquals(0, PositionFormatter.minutesAgo("2026-11-28T12:03:00Z", now)); // futur
        assertEquals(-1, PositionFormatter.minutesAgo(null, now));
        assertEquals(-1, PositionFormatter.minutesAgo("abc", now));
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
    public void oneDecimalUsesLanguageSeparator() {
        assertEquals("12,3", PositionFormatter.oneDecimal(12.345, Locale.FRANCE));
        assertEquals("12.3", PositionFormatter.oneDecimal(12.345, Locale.US));
    }
}
