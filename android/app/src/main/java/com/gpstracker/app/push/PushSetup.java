package com.gpstracker.app.push;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import com.gpstracker.app.BuildConfig;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.model.DeviceTokenRequest;
import com.gpstracker.app.auth.TokenManager;
import com.gpstracker.app.demo.DemoMode;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Notifications push (Firebase Cloud Messaging), sans fichier google-services.json :
 * les identifiants Firebase viennent de BuildConfig (secrets GitHub au moment du build).
 * Sans identifiants (build local, CI sans secrets) ou en mode démo : push désactivé,
 * l'alerte du Mode Garde s'affiche quand l'app est ouverte.
 */
public final class PushSetup {

    private static final String TAG = "PushSetup";
    private static final String PREFS = "push";
    private static final String KEY_TOKEN = "fcm_token";

    private PushSetup() {
    }

    /** Les identifiants Firebase ont été fournis au build. */
    public static boolean isAvailable() {
        return !BuildConfig.FIREBASE_APP_ID.isEmpty() && !BuildConfig.FIREBASE_API_KEY.isEmpty()
                && !BuildConfig.FIREBASE_PROJECT_ID.isEmpty() && !BuildConfig.FIREBASE_SENDER_ID.isEmpty();
    }

    /** À appeler au démarrage de l'app (Application.onCreate). */
    public static void init(Context context) {
        if (!isAvailable() || !FirebaseApp.getApps(context).isEmpty()) {
            return;
        }
        try {
            FirebaseApp.initializeApp(context, new FirebaseOptions.Builder()
                    .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                    .setApiKey(BuildConfig.FIREBASE_API_KEY)
                    .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                    .setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID)
                    .build());
        } catch (RuntimeException e) {
            Log.w(TAG, "Firebase non initialisé", e);
        }
    }

    private static boolean ready(Context context) {
        return isAvailable() && !DemoMode.isEnabled(context) && !FirebaseApp.getApps(context).isEmpty();
    }

    /** Après la connexion : envoie le jeton du téléphone au serveur (POST /devices). */
    public static void register(Context context) {
        Context app = context.getApplicationContext();
        if (!ready(app) || !new TokenManager(app).isLoggedIn()) {
            return;
        }
        FirebaseMessaging.getInstance().getToken().addOnCompleteListener(task -> {
            if (task.isSuccessful() && task.getResult() != null) {
                send(app, task.getResult());
            }
        });
    }

    /** Nouveau jeton Firebase (réinstallation, renouvellement). */
    static void send(Context app, String fcmToken) {
        prefs(app).edit().putString(KEY_TOKEN, fcmToken).apply();
        if (DemoMode.isEnabled(app) || !new TokenManager(app).isLoggedIn()) {
            return;
        }
        ApiClient.vehicles(app).registerDevice(new DeviceTokenRequest(fcmToken)).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(@NonNull Call<Void> call, @NonNull Response<Void> response) {
                // 204 attendu ; en cas d'échec on réessaie à la prochaine ouverture
            }

            @Override
            public void onFailure(@NonNull Call<Void> call, @NonNull Throwable t) {
            }
        });
    }

    /** Avant la déconnexion : ce téléphone ne reçoit plus les alertes de ce compte. */
    public static void unregister(Context context) {
        Context app = context.getApplicationContext();
        String fcmToken = prefs(app).getString(KEY_TOKEN, null);
        String auth = new TokenManager(app).getToken();
        if (fcmToken == null || auth == null || DemoMode.isEnabled(app)) {
            return;
        }
        ApiClient.vehicles(app).unregisterDevice("Bearer " + auth, new DeviceTokenRequest(fcmToken))
                .enqueue(new Callback<Void>() {
                    @Override
                    public void onResponse(@NonNull Call<Void> call, @NonNull Response<Void> response) {
                    }

                    @Override
                    public void onFailure(@NonNull Call<Void> call, @NonNull Throwable t) {
                    }
                });
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
