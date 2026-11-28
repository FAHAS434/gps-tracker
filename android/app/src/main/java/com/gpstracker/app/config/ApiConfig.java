package com.gpstracker.app.config;

/**
 * SEUL fichier à modifier pour changer l'adresse de l'API.
 *
 * - Émulateur Android Studio : "http://10.0.2.2:8000/"
 *   (10.0.2.2 = le "localhost" du PC vu depuis l'émulateur)
 * - Téléphone réel sur le même Wi-Fi : "http://192.168.1.XX:8000/"
 *   (IP du PC : commande ipconfig sous Windows ; lancer l'API avec --host 0.0.0.0)
 * - Production : "https://api.mon-domaine.com/"
 *
 * L'URL doit se terminer par "/".
 */
public final class ApiConfig {

    public static final String BASE_URL = "http://10.0.2.2:8000/";

    /** Délai maximum d'un appel réseau (secondes). */
    public static final int TIMEOUT_SECONDS = 15;

    private ApiConfig() {
    }
}
