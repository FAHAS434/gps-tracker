package com.gpstracker.app.util;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extrait l'IMEI du texte lu sur l'étiquette d'un boîtier GPS (code-barres ou QR).
 * Exemples de contenus : "359710000000001", "IMEI:359710000000001",
 * "IMEI 359710000000001 SN 1234567 MODEL GT06N".
 * Classe Java pure : testable avec JUnit.
 */
public final class ImeiParser {

    private static final Pattern FIFTEEN_DIGITS = Pattern.compile("(?<![0-9])[0-9]{15}(?![0-9])");
    private static final Pattern TRACKER_ID = Pattern.compile("^[A-Za-z0-9]{1,20}$");

    private ImeiParser() {
    }

    /** IMEI trouvé (15 chiffres, de préférence avec chiffre de contrôle valide), sinon null. */
    public static String extract(String scanned) {
        if (scanned == null) {
            return null;
        }
        List<String> candidates = new ArrayList<>();
        Matcher m = FIFTEEN_DIGITS.matcher(scanned);
        while (m.find()) {
            candidates.add(m.group());
        }
        for (String c : candidates) {
            if (isValidImei(c)) {
                return c;
            }
        }
        if (!candidates.isEmpty()) {
            return candidates.get(0);
        }
        // Certains traceurs utilisent un autre identifiant (lettres + chiffres, 20 max)
        String compact = scanned.trim();
        return TRACKER_ID.matcher(compact).matches() ? compact : null;
    }

    /** Vrai si 15 chiffres et chiffre de contrôle (algorithme de Luhn) correct. */
    public static boolean isValidImei(String imei) {
        if (imei == null || !imei.matches("[0-9]{15}")) {
            return false;
        }
        int sum = 0;
        for (int i = 0; i < 15; i++) {
            int digit = imei.charAt(i) - '0';
            if (i % 2 == 1) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
        }
        return sum % 10 == 0;
    }
}
