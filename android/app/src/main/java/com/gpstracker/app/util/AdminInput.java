package com.gpstracker.app.util;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Vérification des formulaires de l'espace admin (mêmes règles que le serveur).
 * Classe Java pure : testable avec JUnit.
 */
public final class AdminInput {

    public enum ClientError { NONE, NAME, EMAIL, PHONE, PASSWORD }

    public enum VehicleError { NONE, BRAND, MODEL, PLATE, IMEI, LIMIT, CLIENT }

    private static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern PHONE = Pattern.compile("^\\+?[0-9][0-9 .-]{5,19}$");
    private static final Pattern IMEI = Pattern.compile("^[A-Za-z0-9]{1,20}$");

    private AdminInput() {
    }

    /** creating = true : mot de passe obligatoire ; en modification, vide = inchangé. */
    public static ClientError validateClient(String name, String email, String phone, String password,
                                             boolean creating) {
        String n = trim(name);
        if (n.isEmpty() || n.length() > 100) {
            return ClientError.NAME;
        }
        if (!EMAIL.matcher(trim(email)).matches()) {
            return ClientError.EMAIL;
        }
        String p = trim(phone);
        if (!p.isEmpty() && !PHONE.matcher(p).matches()) {
            return ClientError.PHONE;
        }
        String pw = password == null ? "" : password;
        if (creating || !pw.isEmpty()) {
            if (pw.length() < 8 || pw.getBytes(StandardCharsets.UTF_8).length > 72) {
                return ClientError.PASSWORD;
            }
        }
        return ClientError.NONE;
    }

    public static VehicleError validateVehicle(String brand, String model, String plate, String imei,
                                               String limit, Integer clientId) {
        String b = trim(brand);
        if (b.isEmpty() || b.length() > 50) {
            return VehicleError.BRAND;
        }
        if (trim(model).length() > 50) {
            return VehicleError.MODEL;
        }
        String pl = trim(plate);
        if (pl.isEmpty() || pl.length() > 20) {
            return VehicleError.PLATE;
        }
        if (!IMEI.matcher(trim(imei)).matches()) {
            return VehicleError.IMEI;
        }
        if (!trim(limit).isEmpty() && parseLimit(limit) == null) {
            return VehicleError.LIMIT;
        }
        if (clientId == null) {
            return VehicleError.CLIENT;
        }
        return VehicleError.NONE;
    }

    /** "90" -> 90 ; vide ou hors 10..250 -> null. */
    public static Integer parseLimit(String limit) {
        try {
            int v = Integer.parseInt(trim(limit));
            return v >= 10 && v <= 250 ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Nom affiché du véhicule : "Dacia Logan" (modèle facultatif). */
    public static String vehicleName(String brand, String model) {
        String m = trim(model);
        return m.isEmpty() ? trim(brand) : trim(brand) + " " + m;
    }

    public static String plate(String plate) {
        return trim(plate).toUpperCase(Locale.ROOT);
    }

    public static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
