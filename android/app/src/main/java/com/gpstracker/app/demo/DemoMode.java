package com.gpstracker.app.demo;

import android.content.Context;

/** Mode démo activé / désactivé (enregistré sur le téléphone). */
public final class DemoMode {

    private static final String PREFS = "demo";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_ADMIN = "admin";

    private DemoMode() {
    }

    public static boolean isEnabled(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, false);
    }

    /** Démo en tant qu'"Admin démo" (sinon "Client démo"). */
    public static boolean isAdmin(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_ADMIN, false);
    }

    public static void setEnabled(Context context, boolean enabled) {
        setEnabled(context, enabled, false);
    }

    public static void setEnabled(Context context, boolean enabled, boolean admin) {
        context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ENABLED, enabled).putBoolean(KEY_ADMIN, enabled && admin).apply();
        if (!enabled) {
            DemoInterceptor.reset();
        }
    }
}
