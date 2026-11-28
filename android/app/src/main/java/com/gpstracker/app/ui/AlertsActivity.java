package com.gpstracker.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.appbar.MaterialToolbar;
import com.gpstracker.app.R;
import com.gpstracker.app.demo.DemoBanner;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.model.AlertItem;
import com.gpstracker.app.api.model.MarkReadRequest;
import com.gpstracker.app.auth.TokenManager;
import com.gpstracker.app.config.ServerConfig;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Liste des alertes (GET /alerts). Les nouvelles sont marquées comme lues à l'ouverture. */
public class AlertsActivity extends AppCompatActivity {

    private static final int LIMIT = 100;

    private SwipeRefreshLayout swipeRefresh;
    private TextView emptyText;
    private AlertAdapter adapter;
    private Call<List<AlertItem>> pendingCall;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_alerts);
        DemoBanner.attach(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        swipeRefresh = findViewById(R.id.swipeRefresh);
        emptyText = findViewById(R.id.emptyText);
        RecyclerView list = findViewById(R.id.alertList);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new AlertAdapter();
        list.setAdapter(adapter);

        swipeRefresh.setOnRefreshListener(this::load);
        load();
    }

    private void load() {
        swipeRefresh.setRefreshing(true);
        pendingCall = ApiClient.vehicles(this).alerts(LIMIT);
        pendingCall.enqueue(new Callback<List<AlertItem>>() {
            @Override
            public void onResponse(@NonNull Call<List<AlertItem>> call,
                                   @NonNull Response<List<AlertItem>> response) {
                swipeRefresh.setRefreshing(false);
                List<AlertItem> alerts = response.body();
                if (response.isSuccessful() && alerts != null) {
                    adapter.setAlerts(alerts);
                    showMessage(alerts.isEmpty() ? getString(R.string.alerts_empty) : null);
                    markUnreadAsRead(alerts);
                } else if (response.code() == 401) {
                    new TokenManager(AlertsActivity.this).clear();
                    Intent intent = new Intent(AlertsActivity.this, LoginActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                } else {
                    showMessage(getString(R.string.error_server, response.code()));
                }
            }

            @Override
            public void onFailure(@NonNull Call<List<AlertItem>> call, @NonNull Throwable t) {
                if (call.isCanceled()) {
                    return;
                }
                swipeRefresh.setRefreshing(false);
                showMessage(getString(R.string.error_network, ServerConfig.getBaseUrl(AlertsActivity.this)));
            }
        });
    }

    /** Marque comme lues les alertes affichées (elles restent en gras jusqu'au prochain chargement). */
    private void markUnreadAsRead(List<AlertItem> alerts) {
        List<Integer> unread = new ArrayList<>();
        for (AlertItem a : alerts) {
            if (!a.read) {
                unread.add(a.id);
            }
        }
        if (unread.isEmpty()) {
            return;
        }
        ApiClient.vehicles(this).markAlertsRead(new MarkReadRequest(unread)).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(@NonNull Call<Void> call, @NonNull Response<Void> response) {
                // rien à faire : ce n'est pas grave si l'appel échoue
            }

            @Override
            public void onFailure(@NonNull Call<Void> call, @NonNull Throwable t) {
                // idem
            }
        });
    }

    private void showMessage(String message) {
        emptyText.setText(message);
        emptyText.setVisibility(message == null ? View.GONE : View.VISIBLE);
    }

    @Override
    protected void onDestroy() {
        if (pendingCall != null) {
            pendingCall.cancel();
        }
        super.onDestroy();
    }
}
