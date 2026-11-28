package com.gpstracker.app.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PhoneNumbersTest {

    @Test
    public void dial() {
        assertEquals("+212612345678", PhoneNumbers.forDial("+212 6 12-34-56-78"));
        assertEquals("0612345678", PhoneNumbers.forDial("06 12 34 56 78"));
        assertEquals("", PhoneNumbers.forDial(null));
    }

    @Test
    public void whatsapp() {
        assertEquals("212612345678", PhoneNumbers.forWhatsApp("+212 6 12 34 56 78"));
        assertEquals("212612345678", PhoneNumbers.forWhatsApp("00212612345678"));
        assertEquals("212612345678", PhoneNumbers.forWhatsApp("06 12 34 56 78"));
        assertEquals("33612345678", PhoneNumbers.forWhatsApp("+33 6 12 34 56 78"));
        assertEquals("", PhoneNumbers.forWhatsApp(null));
    }

    @Test
    public void workshopNumber() {
        String phone = com.gpstracker.app.config.ApiConfig.WORKSHOP_PHONE;
        assertEquals("+212668476689", PhoneNumbers.forDial(phone));      // tel:+212668476689
        assertEquals("212668476689", PhoneNumbers.forWhatsApp(phone));   // https://wa.me/212668476689
    }
}
