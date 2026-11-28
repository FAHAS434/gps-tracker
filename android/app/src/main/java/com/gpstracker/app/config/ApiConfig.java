package com.gpstracker.app.config;

/**
 * Adresse PAR DÉFAUT de l'API.
 *
 * Elle peut être changée sans recompiler, depuis l'app :
 * écran de connexion -> appui LONG sur le titre "GPS Tracker".
 * (voir ServerConfig : l'adresse choisie est enregistrée sur le téléphone)
 *
 * Exemples :
 * - Render (production)       : "https://gps-tracker-api.onrender.com/"
 * - Émulateur Android Studio  : "http://10.0.2.2:8000/"
 * - Téléphone + PC même Wi-Fi : "http://192.168.1.XX:8000/"
 *
 * L'URL doit se terminer par "/".
 */
public final class ApiConfig {

    public static final String BASE_URL = "https://gps-tracker-api.onrender.com/";

    /**
     * Délai maximum d'un appel réseau (secondes).
     * 60 s : sur le plan gratuit de Render, le serveur se met en veille après
     * 15 min sans visite ; le premier appel peut prendre ~50 s le temps qu'il redémarre.
     */
    public static final int TIMEOUT_SECONDS = 60;

    /**
     * Numéro de l'atelier (bouton "Contacter l'atelier" : appel et WhatsApp).
     * Format international, ex. "+212 6 12 34 56 78". À REMPLACER par le vrai numéro.
     */
    public static final String WORKSHOP_PHONE = "+212 600 000 000";

    private ApiConfig() {
    }
}
