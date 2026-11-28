package com.gpstracker.app.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class TripTimelineTest {

    private static final List<String> TIMES = Arrays.asList(
            "2026-11-03T08:00:00Z", "2026-11-03T08:00:30Z", "2026-11-03T08:01:00Z",
            "2026-11-03T08:01:30Z", "2026-11-03T08:02:00Z");

    @Test
    public void rangeOfTrip() {
        assertArrayEquals(new int[]{1, 3}, TripTimeline.range(TIMES, "2026-11-03T08:00:30Z", "2026-11-03T08:01:30Z"));
        // même instant écrit avec un décalage horaire
        assertArrayEquals(new int[]{1, 3}, TripTimeline.range(TIMES, "2026-11-03T09:00:30+01:00", "2026-11-03T09:01:30+01:00"));
        assertNull(TripTimeline.range(TIMES, "2026-11-03T10:00:00Z", "2026-11-03T11:00:00Z"));
        assertNull(TripTimeline.range(TIMES, "x", "2026-11-03T11:00:00Z"));
    }

    @Test
    public void replayStep() {
        assertEquals(1, TripTimeline.step(60, 300));      // trajet court : point par point
        assertEquals(10, TripTimeline.step(2880, 300));   // journée entière : ~300 images
        assertEquals(1, TripTimeline.step(0, 300));
    }

    @Test
    public void dates() {
        org.junit.Assert.assertTrue(TripTimeline.isAfter("2026-11-03T08:00:30Z", "2026-11-03T08:00:00Z"));
        org.junit.Assert.assertFalse(TripTimeline.isAfter("2026-11-03T08:00:00Z", "2026-11-03T09:00:00+01:00"));
        org.junit.Assert.assertFalse(TripTimeline.isAfter(null, "2026-11-03T08:00:00Z"));
        java.time.ZoneId casa = java.time.ZoneOffset.ofHours(1); // UTC+1, comme le Maroc hors ramadan
        assertEquals("2026-11-04", TripTimeline.localDate("2026-11-03T23:30:00Z", casa));
        assertEquals("2026-11-03", TripTimeline.localDate("2026-11-03T22:30:00Z", casa));
        assertEquals("", TripTimeline.localDate("hier", casa));
    }

    @Test
    public void formats() {
        assertEquals(80, TripTimeline.minutesBetween("2026-11-03T08:00:00Z", "2026-11-03T09:20:59Z"));
        assertEquals(0, TripTimeline.minutesBetween("2026-11-03T09:00:00Z", "2026-11-03T08:00:00Z"));
        assertEquals("12,6 V", TripTimeline.volts(12.62));
        assertEquals("▮▮▮▯▯", TripTimeline.bars(3));
        assertEquals("▮▮▮▮▮", TripTimeline.bars(9));
        assertEquals("▯▯▯▯▯", TripTimeline.bars(-1));
    }
}
