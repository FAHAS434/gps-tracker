package com.gpstracker.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ImeiParserTest {

    // 490154203237518 : IMEI d'exemple valide (chiffre de contrôle Luhn = 8)
    private static final String VALID = "490154203237518";

    @Test
    public void luhnCheckDigit() {
        assertTrue(ImeiParser.isValidImei(VALID));
        assertFalse(ImeiParser.isValidImei("490154203237519"));
        assertFalse(ImeiParser.isValidImei("49015420323751"));
        assertFalse(ImeiParser.isValidImei(null));
    }

    @Test
    public void extractFromLabelFormats() {
        assertEquals(VALID, ImeiParser.extract(VALID));
        assertEquals(VALID, ImeiParser.extract("IMEI:" + VALID));
        assertEquals(VALID, ImeiParser.extract("IMEI " + VALID + " SN 1234567 MODEL GT06N"));
        assertEquals(VALID, ImeiParser.extract("  " + VALID + "\n"));
    }

    @Test
    public void prefersValidImeiWhenSeveralNumbers() {
        // un numéro de série de 15 chiffres (invalide) avant le vrai IMEI
        assertEquals(VALID, ImeiParser.extract("SN:123456789012345 IMEI:" + VALID));
    }

    @Test
    public void doesNotCutLongerNumbers() {
        // 16 chiffres : pas un IMEI, et ce n'est pas un identifiant alphanumérique court
        assertEquals("1234567890123456", ImeiParser.extract("1234567890123456"));
        assertNull(ImeiParser.extract("123456789012345678901"));
    }

    @Test
    public void otherTrackerIdsAndGarbage() {
        assertEquals("ABC123", ImeiParser.extract(" ABC123 "));
        assertNull(ImeiParser.extract("https://exemple.ma/produit?id=4"));
        assertNull(ImeiParser.extract(""));
        assertNull(ImeiParser.extract(null));
    }
}
