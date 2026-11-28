package com.gpstracker.app.util;

/**
 * Numéros de téléphone pour l'appel et WhatsApp.
 * Classe Java pure (sans Android) : testable avec JUnit.
 */
public final class PhoneNumbers {

    private PhoneNumbers() {
    }

    /** "+212 6 12-34-56-78" -> "+212612345678" (pour tel:). */
    public static String forDial(String phone) {
        if (phone == null) {
            return "";
        }
        String digits = phone.replaceAll("[^0-9]", "");
        return phone.trim().startsWith("+") ? "+" + digits : digits;
    }

    /**
     * Chiffres seuls au format international, pour https://wa.me/<numéro>.
     * "+212 6 12 34 56 78" -> "212612345678" ; "00212..." -> "212..." ;
     * "06 12 34 56 78" (numéro marocain local) -> "212612345678".
     */
    public static String forWhatsApp(String phone) {
        if (phone == null) {
            return "";
        }
        String trimmed = phone.trim();
        String digits = trimmed.replaceAll("[^0-9]", "");
        if (trimmed.startsWith("+")) {
            return digits;
        }
        if (digits.startsWith("00")) {
            return digits.substring(2);
        }
        if (digits.startsWith("0") && digits.length() == 10) {
            return "212" + digits.substring(1); // Maroc : 0X XX XX XX XX
        }
        return digits;
    }
}
