package com.gpstracker.app.ui.admin;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.model.VehicleRequestItem;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Accueil de l'espace admin : Clients, Véhicules, Demandes, Carte de la flotte. */
public class AdminActivity extends AdminBaseActivity {

    private TextView requestsDetail;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin);
        setupAdminScreen(R.string.admin_title);

        findViewById(R.id.cardClients).setOnClickListener(v -> startActivity(new Intent(this, AdminClientsActivity.class)));
        findViewById(R.id.cardVehicles).setOnClickListener(v -> startActivity(new Intent(this, AdminVehiclesActivity.class)));
        findViewById(R.id.cardRequests).setOnClickListener(v -> startActivity(new Intent(this, AdminRequestsActivity.class)));
        findViewById(R.id.cardFleet).setOnClickListener(v -> startActivity(new Intent(this, FleetMapActivity.class)));
        requestsDetail = findViewById(R.id.requestsDetail);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Nombre de demandes en attente
        ApiClient.admin(this).requests("pending").enqueue(new Callback<List<VehicleRequestItem>>() {
            @Override
            public void onResponse(@NonNull Call<List<VehicleRequestItem>> call,
                                   @NonNull Response<List<VehicleRequestItem>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    requestsDetail.setText(getResources().getQuantityString(R.plurals.admin_requests_pending,
                            response.body().size(), response.body().size()));
                }
            }

            @Override
            public void onFailure(@NonNull Call<List<VehicleRequestItem>> call, @NonNull Throwable t) {
                // le compteur reste vide
            }
        });
    }
}
