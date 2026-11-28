package com.gpstracker.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatActivity;

import com.gpstracker.app.R;

/** Écran de démarrage (logo + "par Fahmi Accessoires"), puis connexion / accueil. */
public class SplashActivity extends AppCompatActivity {

    private static final long DURATION_MS = 1200;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable next = () -> {
        // LoginActivity passe directement à l'accueil si l'utilisateur est déjà connecté
        startActivity(new Intent(this, LoginActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.postDelayed(next, DURATION_MS);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(next); // pas de saut d'écran si l'utilisateur quitte
        super.onPause();
    }
}
