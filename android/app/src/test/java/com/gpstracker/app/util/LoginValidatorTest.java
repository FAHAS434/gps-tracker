package com.gpstracker.app.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class LoginValidatorTest {

    @Test
    public void validCredentials() {
        assertEquals(LoginValidator.Error.NONE, LoginValidator.validate("admin@example.com", "Admin123!"));
    }

    @Test
    public void emailWithSpacesIsAccepted() {
        assertEquals(LoginValidator.Error.NONE, LoginValidator.validate("  admin@example.com ", "x"));
    }

    @Test
    public void emptyEmail() {
        assertEquals(LoginValidator.Error.EMAIL_EMPTY, LoginValidator.validate("", "x"));
        assertEquals(LoginValidator.Error.EMAIL_EMPTY, LoginValidator.validate("   ", "x"));
        assertEquals(LoginValidator.Error.EMAIL_EMPTY, LoginValidator.validate(null, "x"));
    }

    @Test
    public void invalidEmail() {
        assertEquals(LoginValidator.Error.EMAIL_INVALID, LoginValidator.validate("admin", "x"));
        assertEquals(LoginValidator.Error.EMAIL_INVALID, LoginValidator.validate("admin@", "x"));
        assertEquals(LoginValidator.Error.EMAIL_INVALID, LoginValidator.validate("admin@example", "x"));
    }

    @Test
    public void emptyPassword() {
        assertEquals(LoginValidator.Error.PASSWORD_EMPTY, LoginValidator.validate("admin@example.com", ""));
        assertEquals(LoginValidator.Error.PASSWORD_EMPTY, LoginValidator.validate("admin@example.com", null));
    }

    @Test
    public void normalizeEmail() {
        assertEquals("admin@example.com", LoginValidator.normalizeEmail("  Admin@Example.COM "));
    }
}
