package com.gpstracker.app.util;

/**
 * Vérification du formulaire "Nouvelle zone" (mêmes règles que le serveur).
 * Classe Java pure (sans Android) : testable avec JUnit.
 */
public final class ZoneInput {

    public static final int MIN_RADIUS_M = 50;
    public static final int MAX_RADIUS_M = 50_000;
    public static final int MAX_NAME_LENGTH = 100;

    private ZoneInput() {
    }

    /** Nom nettoyé, ou null s'il est vide ou trop long. */
    public static String name(String input) {
        if (input == null) {
            return null;
        }
        String value = input.trim();
        return value.isEmpty() || value.length() > MAX_NAME_LENGTH ? null : value;
    }

    /** Rayon en mètres, ou null s'il n'est pas un entier entre 50 et 50 000. */
    public static Integer radius(String input) {
        if (input == null) {
            return null;
        }
        try {
            int value = Integer.parseInt(input.trim().replace(" ", ""));
            return value >= MIN_RADIUS_M && value <= MAX_RADIUS_M ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
