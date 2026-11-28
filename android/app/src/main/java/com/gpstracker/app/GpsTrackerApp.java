package com.gpstracker.app;

import android.app.Application;

import com.gpstracker.app.push.GuardNotifier;
import com.gpstracker.app.push.PushSetup;

/** Démarrage de l'app : Firebase (si configuré) et canal de notification du Mode Garde. */
public class GpsTrackerApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        PushSetup.init(this);
        GuardNotifier.createChannel(this);
    }
}
