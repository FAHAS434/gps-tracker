package com.gpstracker.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.gpstracker.app.util.AdminInput.ClientError;
import com.gpstracker.app.util.AdminInput.VehicleError;

import org.junit.Test;

public class AdminInputTest {

    @Test
    public void clientCreate() {
        assertEquals(ClientError.NONE, AdminInput.validateClient("Karim", "karim@test.ma", "+212 6 68 47 66 89", "Secret123", true));
        assertEquals(ClientError.NONE, AdminInput.validateClient("Karim", "karim@test.ma", "", "Secret123", true));
        assertEquals(ClientError.NAME, AdminInput.validateClient(" ", "karim@test.ma", "", "Secret123", true));
        assertEquals(ClientError.EMAIL, AdminInput.validateClient("Karim", "karim@", "", "Secret123", true));
        assertEquals(ClientError.PHONE, AdminInput.validateClient("Karim", "karim@test.ma", "abc", "Secret123", true));
        assertEquals(ClientError.PASSWORD, AdminInput.validateClient("Karim", "karim@test.ma", "", "court", true));
        assertEquals(ClientError.PASSWORD, AdminInput.validateClient("Karim", "karim@test.ma", "", "", true));
    }

    @Test
    public void clientEditPasswordOptional() {
        assertEquals(ClientError.NONE, AdminInput.validateClient("Karim", "karim@test.ma", "0612345678", "", false));
        assertEquals(ClientError.PASSWORD, AdminInput.validateClient("Karim", "karim@test.ma", "", "court", false));
    }

    @Test
    public void vehicle() {
        assertEquals(VehicleError.NONE, AdminInput.validateVehicle("Dacia", "Logan", "12345-A-1", "490154203237518", "90", 2));
        assertEquals(VehicleError.NONE, AdminInput.validateVehicle("Dacia", "", "12345-A-1", "ABC123", "", 2));
        assertEquals(VehicleError.BRAND, AdminInput.validateVehicle("", "Logan", "1", "1", "", 2));
        assertEquals(VehicleError.PLATE, AdminInput.validateVehicle("Dacia", "Logan", "  ", "1", "", 2));
        assertEquals(VehicleError.IMEI, AdminInput.validateVehicle("Dacia", "Logan", "1", "IMEI:1", "", 2));
        assertEquals(VehicleError.LIMIT, AdminInput.validateVehicle("Dacia", "Logan", "1", "1", "5", 2));
        assertEquals(VehicleError.CLIENT, AdminInput.validateVehicle("Dacia", "Logan", "1", "1", "", null));
    }

    @Test
    public void helpers() {
        assertEquals(Integer.valueOf(90), AdminInput.parseLimit(" 90 "));
        assertNull(AdminInput.parseLimit("300"));
        assertNull(AdminInput.parseLimit(""));
        assertEquals("Dacia Logan", AdminInput.vehicleName(" Dacia ", " Logan "));
        assertEquals("Dacia", AdminInput.vehicleName("Dacia", ""));
        assertEquals("12345-A-1", AdminInput.plate(" 12345-a-1 "));
    }
}
