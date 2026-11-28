package com.gpstracker.app.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.util.Locale;

import org.junit.Test;

public class StatsMathTest {

    private static LocalDate d(int m, int day) {
        return LocalDate.of(2026, m, day);
    }

    @Test
    public void periodsHaveSameLength() {
        LocalDate[][] p = StatsMath.periods(d(3, 31)); // mardi 31 mars
        assertArrayEquals(new LocalDate[]{d(3, 31), d(3, 31), d(3, 30), d(3, 30)}, p[0]);
        assertArrayEquals(new LocalDate[]{d(3, 30), d(3, 31), d(3, 23), d(3, 24)}, p[1]);
        assertArrayEquals(new LocalDate[]{d(3, 1), d(3, 31), d(2, 1), d(2, 28)}, p[2]);
        // lundi : la semaine commence aujourd'hui
        assertEquals(d(11, 16), StatsMath.periods(d(11, 16))[1][0]);
    }

    @Test
    public void fuel() {
        assertEquals(8.0, StatsMath.liters(100, 8.0), 1e-9);
        assertEquals(1.0, StatsMath.liters(12.3, 8.0), 1e-9);
        assertNull(StatsMath.liters(100, null));
        assertEquals(13.28, StatsMath.cost(12.3, 8.0, 13.5), 1e-9);
        assertNull(StatsMath.cost(100, 8.0, null));
    }

    @Test
    public void formats() {
        assertEquals("▲ +12 %", StatsMath.change(12.4, 5, Locale.FRANCE));
        assertEquals("▼ −5 %", StatsMath.change(-5.0, -2, Locale.FRANCE));
        assertEquals("= 0 %", StatsMath.change(0.2, 0, Locale.FRANCE));
        assertEquals("▲ +3,2 km", StatsMath.change(null, 3.2, Locale.FRANCE));
        assertEquals(8.5, StatsMath.parseDecimal(" 8,5 "), 1e-9);
        assertNull(StatsMath.parseDecimal(""));
        assertTrue(StatsMath.parseDecimal("abc").isNaN());
        assertEquals("110,50", StatsMath.money(110.5, Locale.FRANCE));
        assertEquals(40, StatsMath.niceMax(10));
        assertEquals(120, StatsMath.niceMax(95));
        assertEquals(140, StatsMath.niceMax(118));
    }
}
