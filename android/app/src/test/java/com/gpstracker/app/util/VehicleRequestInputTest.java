package com.gpstracker.app.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class VehicleRequestInputTest {

    @Test
    public void valid() {
        assertEquals(VehicleRequestInput.Error.NONE, VehicleRequestInput.validate("Dacia", "Logan", "12345-A-1"));
        assertEquals(VehicleRequestInput.Error.NONE, VehicleRequestInput.validate(" داسيا ", "لوغان", "12345-أ-1"));
    }

    @Test
    public void errorsInFormOrder() {
        assertEquals(VehicleRequestInput.Error.BRAND, VehicleRequestInput.validate("  ", "Logan", "1"));
        assertEquals(VehicleRequestInput.Error.MODEL, VehicleRequestInput.validate("Dacia", null, "1"));
        assertEquals(VehicleRequestInput.Error.PLATE, VehicleRequestInput.validate("Dacia", "Logan", ""));
        assertEquals(VehicleRequestInput.Error.PLATE,
                VehicleRequestInput.validate("Dacia", "Logan", "123456789012345678901"));
        assertEquals(VehicleRequestInput.Error.BRAND,
                VehicleRequestInput.validate(new String(new char[51]).replace('\0', 'a'), "Logan", "1"));
    }

    @Test
    public void normalizePlate() {
        assertEquals("12345-A-1", VehicleRequestInput.normalizePlate(" 12345-a-1 "));
        assertEquals("", VehicleRequestInput.normalizePlate(null));
    }
}
