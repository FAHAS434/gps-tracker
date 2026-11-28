package com.gpstracker.app.util;

import java.nio.charset.StandardCharsets;

/**
 * Vérification du formulaire "Changer le mot de passe" (mêmes règles que le serveur).
 * Classe Java pure (sans Android) : testable avec JUnit.
 */
public final class PasswordInput {

    public enum Error { NONE, CURRENT_EMPTY, TOO_SHORT, TOO_LONG, MISMATCH, SAME_AS_CURRENT }

    public static final int MIN_LENGTH = 8;
    public static final int MAX_BYTES = 72; // limite de bcrypt

    private PasswordInput() {
    }

    public static Error validate(String current, String newPassword, String confirm) {
        if (current == null || current.isEmpty()) {
            return Error.CURRENT_EMPTY;
        }
        if (newPassword == null || newPassword.length() < MIN_LENGTH) {
            return Error.TOO_SHORT;
        }
        if (newPassword.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            return Error.TOO_LONG;
        }
        if (!newPassword.equals(confirm)) {
            return Error.MISMATCH;
        }
        if (newPassword.equals(current)) {
            return Error.SAME_AS_CURRENT;
        }
        return Error.NONE;
    }
}
