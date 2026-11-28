package com.gpstracker.app.ui.admin;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.appbar.MaterialToolbar;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.ApiErrors;
import com.gpstracker.app.api.model.VehicleRequestItem;
import com.gpstracker.app.util.PositionFormatter;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Admin : demandes d'ajout de véhicule des clients. */
public class AdminRequestsActivity extends AdminBaseActivity {

    private SwipeRefreshLayout swipe;
    private TextView emptyText;
    private final AdminRowAdapter adapter = new AdminRowAdapter();
    private boolean showDone;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_list);
        setupAdminScreen(R.string.admin_requests);
        findViewById(R.id.fab).setVisibility(View.GONE);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.inflateMenu(R.menu.menu_admin_requests);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_show_done) {
                showDone = !showDone;
                item.setChecked(showDone);
                load();
                return true;
            }
            return false;
        });

        swipe = findViewById(R.id.swipeRefresh);
        emptyText = findViewById(R.id.emptyText);
        RecyclerView list = findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
        swipe.setOnRefreshListener(this::load);
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        swipe.setRefreshing(true);
        ApiClient.admin(this).requests(showDone ? null : "pending").enqueue(new Callback<List<VehicleRequestItem>>() {
            @Override
            public void onResponse(@NonNull Call<List<VehicleRequestItem>> call,
                                   @NonNull Response<List<VehicleRequestItem>> response) {
                swipe.setRefreshing(false);
                List<VehicleRequestItem> requests = response.body();
                if (!response.isSuccessful() || requests == null) {
                    showMessage(getString(R.string.error_server, response.code()));
                    return;
                }
                List<AdminRowAdapter.Row> rows = new ArrayList<>();
                for (VehicleRequestItem r : requests) {
                    boolean pending = "pending".equals(r.status);
                    AdminRowAdapter.Row row = new AdminRowAdapter.Row();
                    row.title = r.brand + " " + r.model + " · " + r.plate;
                    row.subtitle = r.userName + " · " + r.userEmail;
                    row.detail = getString(R.string.admin_request_detail, r.id,
                            PositionFormatter.dateTime(r.createdAt, ZoneId.systemDefault()),
                            getString(pending ? R.string.admin_status_pending : R.string.admin_status_done));
                    row.color = pending ? Color.parseColor("#EF6C00") : Color.parseColor("#2E7D32");
                    row.primaryLabel = getString(R.string.admin_create_vehicle);
                    row.onPrimary = () -> startActivity(VehicleFormActivity.fromRequest(AdminRequestsActivity.this, r));
                    if (pending) {
                        row.secondaryLabel = getString(R.string.admin_mark_done);
                        row.onSecondary = () -> markDone(r);
                    }
                    rows.add(row);
                }
                adapter.setRows(rows);
                showMessage(requests.isEmpty() ? getString(R.string.admin_no_requests) : null);
            }

            @Override
            public void onFailure(@NonNull Call<List<VehicleRequestItem>> call, @NonNull Throwable t) {
                swipe.setRefreshing(false);
                showMessage(getString(R.string.error_network_short));
            }
        });
    }

    private void markDone(VehicleRequestItem r) {
        ApiClient.admin(this).markRequestDone(r.id).enqueue(new Callback<VehicleRequestItem>() {
            @Override
            public void onResponse(@NonNull Call<VehicleRequestItem> call, @NonNull Response<VehicleRequestItem> response) {
                if (response.isSuccessful()) {
                    toast(getString(R.string.admin_request_done, r.id));
                    load();
                } else {
                    String detail = ApiErrors.detail(response);
                    toast(detail != null ? detail : getString(R.string.error_server, response.code()));
                }
            }

            @Override
            public void onFailure(@NonNull Call<VehicleRequestItem> call, @NonNull Throwable t) {
                toast(getString(R.string.error_network_short));
            }
        });
    }

    private void showMessage(String message) {
        emptyText.setText(message);
        emptyText.setVisibility(message == null ? View.GONE : View.VISIBLE);
    }
}
