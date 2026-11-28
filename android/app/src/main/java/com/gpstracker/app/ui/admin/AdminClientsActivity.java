package com.gpstracker.app.ui.admin;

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

/** Admin : liste des clients, création et modification. */
public class AdminClientsActivity extends AdminBaseActivity {

    private SwipeRefreshLayout swipe;
    private TextView emptyText;
    private final AdminRowAdapter adapter = new AdminRowAdapter();
    private final Map<Integer, Integer> vehicleCount = new HashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_list);
        setupAdminScreen(R.string.admin_clients);

        swipe = findViewById(R.id.swipeRefresh);
        emptyText = findViewById(R.id.emptyText);
        RecyclerView list = findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
        swipe.setOnRefreshListener(this::load);

        ExtendedFloatingActionButton fab = findViewById(R.id.fab);
        fab.setText(R.string.admin_client_new);
        fab.setOnClickListener(v -> ClientFormDialog.show(this, null, this::load));
        load();
    }

    private void load() {
        swipe.setRefreshing(true);
        // Nombre de véhicules par client (affiché sous chaque client)
        ApiClient.vehicles(this).list().enqueue(new Callback<List<Vehicle>>() {
            @Override
            public void onResponse(@NonNull Call<List<Vehicle>> call, @NonNull Response<List<Vehicle>> response) {
                vehicleCount.clear();
                if (response.body() != null) {
                    for (Vehicle v : response.body()) {
                        Integer n = vehicleCount.get(v.userId);
                        vehicleCount.put(v.userId, n == null ? 1 : n + 1);
                    }
                }
                loadClients();
            }

            @Override
            public void onFailure(@NonNull Call<List<Vehicle>> call, @NonNull Throwable t) {
                loadClients();
            }
        });
    }

    private void loadClients() {
        ApiClient.admin(this).clients("client").enqueue(new Callback<List<UserResponse>>() {
            @Override
            public void onResponse(@NonNull Call<List<UserResponse>> call, @NonNull Response<List<UserResponse>> response) {
                swipe.setRefreshing(false);
                List<UserResponse> clients = response.body();
                if (!response.isSuccessful() || clients == null) {
                    showMessage(getString(R.string.error_server, response.code()));
                    return;
                }
                List<AdminRowAdapter.Row> rows = new ArrayList<>();
                for (UserResponse c : clients) {
                    AdminRowAdapter.Row row = new AdminRowAdapter.Row();
                    row.title = c.name;
                    row.subtitle = c.phone == null ? c.email : c.email + " · " + c.phone;
                    Integer n = vehicleCount.get(c.id);
                    int count = n == null ? 0 : n;
                    row.detail = getResources().getQuantityString(R.plurals.admin_vehicle_count, count, count);
                    row.onClick = () -> ClientFormDialog.show(AdminClientsActivity.this, c, AdminClientsActivity.this::load);
                    rows.add(row);
                }
                adapter.setRows(rows);
                showMessage(clients.isEmpty() ? getString(R.string.admin_no_clients) : null);
            }

            @Override
            public void onFailure(@NonNull Call<List<UserResponse>> call, @NonNull Throwable t) {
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
