package com.gpstracker.app.config;

import android.content.Context;
import android.content.SharedPreferences;

/** Adresse du serveur choisie dans l'app (sinon la valeur par défaut d'ApiConfig). */
public final class ServerConfig {

    private static final String PREFS = "server";
    private static final String KEY_BASE_URL = "base_url";

    private ServerConfig() {
    }

    public static String getBaseUrl(Context context) {
        return prefs(context).getString(KEY_BASE_URL, ApiConfig.BASE_URL);
    }

    public static boolean isDefault(Context context) {
        return !prefs(context).contains(KEY_BASE_URL);
    }

    /** url doit déjà être normalisée (ServerUrl.normalize). */
    public static void setBaseUrl(Context context, String url) {
        prefs(context).edit().putString(KEY_BASE_URL, url).apply();
    }

    public static void reset(Context context) {
        prefs(context).edit().remove(KEY_BASE_URL).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
