package com.gpstracker.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.model.UserResponse;
import com.gpstracker.app.auth.TokenManager;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Écran affiché après connexion. Appelle GET /auth/me avec le token
 * pour prouver qu'il fonctionne. (Les véhicules et la carte viendront ensuite.)
 */
public class MainActivity extends AppCompatActivity {

    private TokenManager tokenManager;
    private TextView welcomeText;
    private TextView roleText;
    private ProgressBar progress;
    private Call<UserResponse> pendingCall;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        tokenManager = new TokenManager(this);
        if (!tokenManager.isLoggedIn()) {
            openLogin();
            return;
        }

        setContentView(R.layout.activity_main);
        welcomeText = findViewById(R.id.welcomeText);
        roleText = findViewById(R.id.roleText);
        progress = findViewById(R.id.progress);
        Button logoutButton = findViewById(R.id.logoutButton);
        logoutButton.setOnClickListener(v -> logout());

        loadCurrentUser();
    }

    private void loadCurrentUser() {
        progress.setVisibility(View.VISIBLE);
        pendingCall = ApiClient.auth(this).me();
        pendingCall.enqueue(new Callback<UserResponse>() {
            @Override
            public void onResponse(@NonNull Call<UserResponse> call,
                                   @NonNull Response<UserResponse> response) {
                progress.setVisibility(View.GONE);
                UserResponse user = response.body();
                if (response.isSuccessful() && user != null) {
                    welcomeText.setText(getString(R.string.welcome, user.name));
                    String role = "admin".equals(user.role)
                            ? getString(R.string.role_admin)
                            : getString(R.string.role_client);
                    roleText.setText(getString(R.string.role_label, role));
                } else if (response.code() == 401) {
                    // Token refusé par le serveur (expiré, clé changée...) : retour à la connexion
                    logout();
                } else {
                    welcomeText.setText(getString(R.string.error_server, response.code()));
                }
            }

            @Override
            public void onFailure(@NonNull Call<UserResponse> call, @NonNull Throwable t) {
                if (call.isCanceled()) {
                    return;
                }
                progress.setVisibility(View.GONE);
                welcomeText.setText(R.string.error_network);
            }
        });
    }

    private void logout() {
        tokenManager.clear();
        openLogin();
    }

    private void openLogin() {
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }

    @Override
    protected void onDestroy() {
        if (pendingCall != null) {
            pendingCall.cancel();
        }
        super.onDestroy();
    }
}
