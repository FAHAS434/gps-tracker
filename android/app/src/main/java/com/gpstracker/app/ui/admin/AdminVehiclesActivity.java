package com.gpstracker.app.ui.admin;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.model.UserResponse;
import com.gpstracker.app.api.model.Vehicle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Admin : tous les véhicules ; toucher pour modifier, bouton pour en créer un. */
public class AdminVehiclesActivity extends AdminBaseActivity {

    private SwipeRefreshLayout swipe;
    private TextView emptyText;
    private final AdminRowAdapter adapter = new AdminRowAdapter();
    private final Map<Integer, String> clientNames = new HashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_list);
        setupAdminScreen(R.string.admin_vehicles);

        swipe = findViewById(R.id.swipeRefresh);
        emptyText = findViewById(R.id.emptyText);
        RecyclerView list = findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
        swipe.setOnRefreshListener(this::load);

        ExtendedFloatingActionButton fab = findViewById(R.id.fab);
        fab.setText(R.string.admin_vehicle_new);
        fab.setOnClickListener(v -> startActivity(new Intent(this, VehicleFormActivity.class)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        load(); // recharge après création / modification
    }

    private void load() {
        swipe.setRefreshing(true);
        ApiClient.admin(this).clients("client").enqueue(new Callback<List<UserResponse>>() {
            @Override
            public void onResponse(@NonNull Call<List<UserResponse>> call, @NonNull Response<List<UserResponse>> response) {
                clientNames.clear();
                if (response.body() != null) {
                    for (UserResponse c : response.body()) {
                        clientNames.put(c.id, c.name);
                    }
                }
                loadVehicles();
            }

            @Override
            public void onFailure(@NonNull Call<List<UserResponse>> call, @NonNull Throwable t) {
                swipe.setRefreshing(false);
                showMessage(getString(R.string.error_network_short));
            }
        });
    }

    private void loadVehicles() {
        ApiClient.vehicles(this).list().enqueue(new Callback<List<Vehicle>>() {
            @Override
            public void onResponse(@NonNull Call<List<Vehicle>> call, @NonNull Response<List<Vehicle>> response) {
                swipe.setRefreshing(false);
                List<Vehicle> vehicles = response.body();
                if (!response.isSuccessful() || vehicles == null) {
                    showMessage(getString(R.string.error_server, response.code()));
                    return;
                }
                List<AdminRowAdapter.Row> rows = new ArrayList<>();
                for (Vehicle v : vehicles) {
                    AdminRowAdapter.Row row = new AdminRowAdapter.Row();
                    row.title = v.name + " · " + v.plate;
                    row.subtitle = getString(R.string.imei_label, v.imei);
                    String owner = clientNames.containsKey(v.userId) ? clientNames.get(v.userId) : "#" + v.userId;
                    String limit = v.speedLimitKmh == null ? "—" : getString(R.string.speed_kmh, v.speedLimitKmh.longValue());
                    row.detail = getString(R.string.admin_vehicle_detail, owner, limit);
                    row.onClick = () -> startActivity(VehicleFormActivity.editIntent(AdminVehiclesActivity.this, v));
                    rows.add(row);
                }
                adapter.setRows(rows);
                showMessage(vehicles.isEmpty() ? getString(R.string.no_vehicles) : null);
            }

            @Override
            public void onFailure(@NonNull Call<List<Vehicle>> call, @NonNull Throwable t) {
                swipe.setRefreshing(false);
                showMessage(getString(R.string.error_network_short));
            }
        });
    }

    private void showMessage(String message) {
        emptyText.setText(message);
        emptyText.setVisibility(message == null ? View.GONE : View.VISIBLE);
    }
}
