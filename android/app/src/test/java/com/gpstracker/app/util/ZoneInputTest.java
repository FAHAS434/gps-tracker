package com.gpstracker.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class ZoneInputTest {

    @Test
    public void validName() {
        assertEquals("Dépôt", ZoneInput.name("  Dépôt "));
        assertEquals("مستودع", ZoneInput.name("مستودع"));
    }

    @Test
    public void invalidName() {
        assertNull(ZoneInput.name(null));
        assertNull(ZoneInput.name("   "));
        assertNull(ZoneInput.name(new String(new char[101]).replace('\0', 'a')));
    }

    @Test
    public void validRadius() {
        assertEquals(Integer.valueOf(500), ZoneInput.radius("500"));
        assertEquals(Integer.valueOf(50), ZoneInput.radius(" 50 "));
        assertEquals(Integer.valueOf(50000), ZoneInput.radius("50 000"));
    }

    @Test
    public void invalidRadius() {
        assertNull(ZoneInput.radius(null));
        assertNull(ZoneInput.radius(""));
        assertNull(ZoneInput.radius("49"));
        assertNull(ZoneInput.radius("50001"));
        assertNull(ZoneInput.radius("abc"));
        assertNull(ZoneInput.radius("12.5"));
    }
}
