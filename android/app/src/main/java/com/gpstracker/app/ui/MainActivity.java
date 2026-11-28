package com.gpstracker.app.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.appbar.MaterialToolbar;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.model.UserResponse;
import com.gpstracker.app.api.model.Vehicle;
import com.gpstracker.app.auth.TokenManager;
import com.gpstracker.app.demo.DemoBanner;
import com.gpstracker.app.demo.DemoMode;
import com.gpstracker.app.push.PushSetup;
import com.gpstracker.app.ui.admin.AdminActivity;
import com.gpstracker.app.config.ServerConfig;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Écran après connexion : nom + rôle de l'utilisateur (GET /auth/me)
 * et liste de ses véhicules (GET /vehicles). Un clic ouvre la carte.
 */
public class MainActivity extends AppCompatActivity {

    private TokenManager tokenManager;
    private String userName;
    private String userEmail;
    private TextView welcomeText;
    private TextView roleText;
    private TextView emptyText;
    private SwipeRefreshLayout swipeRefresh;
    private VehicleAdapter adapter;

    /** Android 13+ : autorisation d'afficher les notifications (alertes du Mode Garde). */
    private final ActivityResultLauncher<String> notificationPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                // refus : les alertes restent visibles dans l'app
            });

    private Call<UserResponse> userCall;
    private Call<List<Vehicle>> vehiclesCall;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        tokenManager = new TokenManager(this);
        if (!tokenManager.isLoggedIn()) {
            openLogin();
            return;
        }

        setContentView(R.layout.activity_main);
        DemoBanner.attach(this);
        UpdateChecker.check(this);
        setupPush();
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_alerts) {
                startActivity(new Intent(this, AlertsActivity.class));
                return true;
            }
            if (item.getItemId() == R.id.action_admin) {
                startActivity(new Intent(this, AdminActivity.class));
                return true;
            }
            if (item.getItemId() == R.id.action_workshop) {
                WorkshopContact.show(this);
                return true;
            }
            if (item.getItemId() == R.id.action_account) {
                startActivity(new Intent(this, AccountActivity.class));
                return true;
            }
            if (item.getItemId() == R.id.action_language) {
                LanguageHelper.showPicker(this);
                return true;
            }
            if (item.getItemId() == R.id.action_logout) {
                logout();
                return true;
            }
            return false;
        });

        welcomeText = findViewById(R.id.welcomeText);
        roleText = findViewById(R.id.roleText);
        emptyText = findViewById(R.id.emptyText);
        swipeRefresh = findViewById(R.id.swipeRefresh);

        // Le client ne crée pas de véhicule : il envoie une demande à l'atelier
        findViewById(R.id.addVehicleButton).setOnClickListener(
                v -> VehicleRequestDialog.show(this, userName, userEmail));

        RecyclerView list = findViewById(R.id.vehicleList);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new VehicleAdapter(this::openMap);
        list.setAdapter(adapter);

        // Tirer vers le bas = recharger
        swipeRefresh.setOnRefreshListener(this::loadVehicles);

        loadCurrentUser();
        loadVehicles();
    }

    private void loadCurrentUser() {
        userCall = ApiClient.auth(this).me();
        userCall.enqueue(new Callback<UserResponse>() {
            @Override
            public void onResponse(@NonNull Call<UserResponse> call,
                                   @NonNull Response<UserResponse> response) {
                UserResponse user = response.body();
                if (response.isSuccessful() && user != null) {
                    userName = user.name;
                    userEmail = user.email;
                    welcomeText.setText(getString(R.string.welcome, user.name));
                    String role = "admin".equals(user.role)
                            ? getString(R.string.role_admin)
                            : getString(R.string.role_client);
                    roleText.setText(getString(R.string.role_label, role));
                    // Espace admin : affiché seulement pour un admin (le serveur vérifie aussi)
                    MaterialToolbar bar = findViewById(R.id.toolbar);
                    bar.getMenu().findItem(R.id.action_admin).setVisible("admin".equals(user.role));
                } else if (response.code() == 401) {
                    // Token refusé par le serveur (expiré, clé changée...) : retour à la connexion
                    logout();
                }
            }

            @Override
            public void onFailure(@NonNull Call<UserResponse> call, @NonNull Throwable t) {
                // L'erreur réseau est déjà affichée par loadVehicles()
            }
        });
    }

    private void loadVehicles() {
        swipeRefresh.setRefreshing(true);
        vehiclesCall = ApiClient.vehicles(this).list();
        vehiclesCall.enqueue(new Callback<List<Vehicle>>() {
            @Override
            public void onResponse(@NonNull Call<List<Vehicle>> call,
                                   @NonNull Response<List<Vehicle>> response) {
                swipeRefresh.setRefreshing(false);
                if (response.isSuccessful() && response.body() != null) {
                    List<Vehicle> vehicles = response.body();
                    adapter.setVehicles(vehicles);
                    showMessage(vehicles.isEmpty() ? getString(R.string.no_vehicles) : null);
                } else if (response.code() == 401) {
                    logout();
                } else {
                    showMessage(getString(R.string.error_server, response.code()));
                }
            }

            @Override
            public void onFailure(@NonNull Call<List<Vehicle>> call, @NonNull Throwable t) {
                if (call.isCanceled()) {
                    return;
                }
                swipeRefresh.setRefreshing(false);
                showMessage(getString(R.string.error_network, ServerConfig.getBaseUrl(MainActivity.this)));
            }
        });
    }

    /** Affiche un message à la place de la liste (null = cacher). */
    private void showMessage(String message) {
        emptyText.setText(message);
        emptyText.setVisibility(message == null ? View.GONE : View.VISIBLE);
    }

    private void openMap(Vehicle vehicle) {
        Intent intent = new Intent(this, MapActivity.class);
        intent.putExtra(MapActivity.EXTRA_VEHICLE_ID, vehicle.id);
        intent.putExtra(MapActivity.EXTRA_VEHICLE_NAME, vehicle.name);
        intent.putExtra(MapActivity.EXTRA_VEHICLE_PLATE, vehicle.plate);
        startActivity(intent);
    }

    /** Notifications push : jeton du téléphone envoyé au serveur + autorisation (Android 13+). */
    private void setupPush() {
        if (!PushSetup.isAvailable() || DemoMode.isEnabled(this)) {
            return;
        }
        PushSetup.register(this);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    private void logout() {
        PushSetup.unregister(this); // avant d'effacer le token de connexion
        tokenManager.clear();
        if (DemoMode.isEnabled(this)) {
            DemoMode.setEnabled(this, false); // quitter la démo
            ApiClient.reset();
        }
        openLogin();
    }

    private void openLogin() {
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }

    @Override
    protected void onDestroy() {
        if (userCall != null) {
            userCall.cancel();
        }
        if (vehiclesCall != null) {
            vehiclesCall.cancel();
        }
        super.onDestroy();
    }
}
