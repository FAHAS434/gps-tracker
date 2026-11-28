package com.gpstracker.app.util;

import java.util.Locale;

/**
 * Formulaire "Ajouter un véhicule" (mêmes règles que le serveur).
 * Classe Java pure (sans Android) : testable avec JUnit.
 */
public final class VehicleRequestInput {

    public enum Error { NONE, BRAND, MODEL, PLATE }

    public static final int MAX_BRAND = 50;
    public static final int MAX_MODEL = 50;
    public static final int MAX_PLATE = 20;

    private VehicleRequestInput() {
    }

    public static Error validate(String brand, String model, String plate) {
        if (!valid(brand, MAX_BRAND)) {
            return Error.BRAND;
        }
        if (!valid(model, MAX_MODEL)) {
            return Error.MODEL;
        }
        if (!valid(plate, MAX_PLATE)) {
            return Error.PLATE;
        }
        return Error.NONE;
    }

    /** " 12345-a-1 " -> "12345-A-1" (comme le serveur). */
    public static String normalizePlate(String plate) {
        return plate == null ? "" : plate.trim().toUpperCase(Locale.ROOT);
    }

    public static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private static boolean valid(String value, int max) {
        String v = clean(value);
        return !v.isEmpty() && v.length() <= max;
    }
}
