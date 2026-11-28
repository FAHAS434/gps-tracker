package com.gpstracker.app.util;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/**
 * Vérifie et normalise l'adresse du serveur saisie dans l'app.
 * Classe Java pure (sans Android) : testable avec JUnit.
 */
public final class ServerUrl {

    private ServerUrl() {
    }

    /**
     * Renvoie l'URL normalisée (se termine par "/"), ou null si elle est invalide.
     * Exemples :
     * - "gps-tracker-api.onrender.com"     -> "https://gps-tracker-api.onrender.com/"
     * - "http://192.168.1.20:8000"         -> "http://192.168.1.20:8000/"
     * - "ftp://x", "", "http://", "a b"    -> null
     */
    public static String normalize(String input) {
        if (input == null) {
            return null;
        }
        String value = input.trim();
        if (value.isEmpty() || value.contains(" ")) {
            return null;
        }
        // Sans "http(s)://" on suppose HTTPS (cas d'un serveur en ligne)
        if (!value.contains("://")) {
            value = "https://" + value;
        }
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!scheme.equals("http") && !scheme.equals("https")) {
                return null;
            }
            if (uri.getHost() == null || uri.getHost().isEmpty()) {
                return null;
            }
            if (uri.getQuery() != null || uri.getFragment() != null || uri.getUserInfo() != null) {
                return null;
            }
            String path = uri.getPath() == null ? "" : uri.getPath();
            if (!path.endsWith("/")) {
                path = path + "/";
            }
            String port = uri.getPort() == -1 ? "" : ":" + uri.getPort();
            return scheme + "://" + uri.getHost().toLowerCase(Locale.ROOT) + port + path;
        } catch (URISyntaxException e) {
            return null;
        }
    }
}
