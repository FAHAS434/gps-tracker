package com.gpstracker.app.util;

import static org.junit.Assert.assertEquals;

import java.util.Locale;

import org.junit.Test;

public class ReportFormatTest {

    @Test
    public void duration() {
        assertEquals("3 h 25", ReportFormat.duration(205));
        assertEquals("0 h 00", ReportFormat.duration(0));
        assertEquals("0 h 00", ReportFormat.duration(-5));
    }

    @Test
    public void monthAndDayInFrench() {
        assertEquals("novembre 2026", ReportFormat.month("2026-11", Locale.FRANCE));
        assertEquals("mar. 03/11", ReportFormat.day("2026-11-03", Locale.FRANCE));
    }

    @Test
    public void invalidValuesAreReturnedAsIs() {
        assertEquals("abc", ReportFormat.month("abc", Locale.FRANCE));
        assertEquals("", ReportFormat.day(null, Locale.FRANCE));
    }
}
