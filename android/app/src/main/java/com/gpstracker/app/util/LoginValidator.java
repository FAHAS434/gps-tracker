package com.gpstracker.app.util;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Vérifie le formulaire de connexion AVANT d'appeler l'API.
 * Classe Java pure (sans Android) : testable avec JUnit.
 */
public final class LoginValidator {

    public enum Error { NONE, EMAIL_EMPTY, EMAIL_INVALID, PASSWORD_EMPTY }

    // Même idée que android.util.Patterns.EMAIL_ADDRESS, mais utilisable hors Android
    private static final Pattern EMAIL = Pattern.compile(
            "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private LoginValidator() {
    }

    public static Error validate(String email, String password) {
        String e = email == null ? "" : email.trim();
        if (e.isEmpty()) {
            return Error.EMAIL_EMPTY;
        }
        if (!EMAIL.matcher(e).matches()) {
            return Error.EMAIL_INVALID;
        }
        if (password == null || password.isEmpty()) {
            return Error.PASSWORD_EMPTY;
        }
        return Error.NONE;
    }

    /** Email nettoyé tel qu'envoyé à l'API (espaces retirés, minuscules). */
    public static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
