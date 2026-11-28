package com.gpstracker.app.demo;

import android.content.Context;

/** Mode démo activé / désactivé (enregistré sur le téléphone). */
public final class DemoMode {

    private static final String PREFS = "demo";
    private static final String KEY_ENABLED = "enabled";

    private DemoMode() {
    }

    public static boolean isEnabled(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, false);
    }

    public static void setEnabled(Context context, boolean enabled) {
        context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ENABLED, enabled).apply();
        if (!enabled) {
            DemoInterceptor.reset();
        }
    }
}
