package com.gpstracker.app.ui.admin;

import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.model.UserResponse;
import com.gpstracker.app.demo.DemoBanner;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Base de tous les écrans de l'espace admin.
 * Sécurité : à l'ouverture, on redemande le rôle au serveur (GET /auth/me) ;
 * si l'utilisateur n'est pas admin, l'écran se ferme. (Le serveur refuse de
 * toute façon les routes admin à un client : 403.)
 */
public abstract class AdminBaseActivity extends AppCompatActivity {

    /** À appeler juste après setContentView. */
    protected void setupAdminScreen(int titleRes) {
        DemoBanner.attach(this);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setTitle(titleRes);
        toolbar.setNavigationOnClickListener(v -> finish());
        checkAdmin();
    }

    private void checkAdmin() {
        ApiClient.auth(this).me().enqueue(new Callback<UserResponse>() {
            @Override
            public void onResponse(@NonNull Call<UserResponse> call, @NonNull Response<UserResponse> response) {
                UserResponse user = response.body();
                if (!response.isSuccessful() || user == null || !"admin".equals(user.role)) {
                    Toast.makeText(AdminBaseActivity.this, R.string.admin_only, Toast.LENGTH_LONG).show();
                    finish();
                }
            }

            @Override
            public void onFailure(@NonNull Call<UserResponse> call, @NonNull Throwable t) {
                // hors ligne : les appels admin échoueront de toute façon (le serveur vérifie le rôle)
            }
        });
    }

    protected void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
