package com.gpstracker.app.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PasswordInputTest {

    @Test
    public void valid() {
        assertEquals(PasswordInput.Error.NONE, PasswordInput.validate("Ancien123", "Nouveau123", "Nouveau123"));
    }

    @Test
    public void errors() {
        assertEquals(PasswordInput.Error.CURRENT_EMPTY, PasswordInput.validate("", "Nouveau123", "Nouveau123"));
        assertEquals(PasswordInput.Error.TOO_SHORT, PasswordInput.validate("Ancien123", "court", "court"));
        assertEquals(PasswordInput.Error.TOO_LONG, PasswordInput.validate("Ancien123",
                new String(new char[40]).replace('\0', 'é'), new String(new char[40]).replace('\0', 'é')));
        assertEquals(PasswordInput.Error.MISMATCH, PasswordInput.validate("Ancien123", "Nouveau123", "Nouveau124"));
        assertEquals(PasswordInput.Error.SAME_AS_CURRENT, PasswordInput.validate("Ancien123", "Ancien123", "Ancien123"));
    }
}
