package com.gpstracker.app.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.ApiErrors;
import com.gpstracker.app.api.model.MileageReport;
import com.gpstracker.app.api.model.ReportRow;
import com.gpstracker.app.demo.DemoBanner;
import com.gpstracker.app.util.PositionFormatter;
import com.gpstracker.app.util.ReportFormat;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Kilométrage d'un véhicule : mois de l'année (GET /reports/monthly), puis
 * jours d'un mois (GET /reports/daily) en touchant un mois.
 */
public class ReportsActivity extends AppCompatActivity {

    public static final String EXTRA_VEHICLE_ID = "vehicle_id";
    public static final String EXTRA_VEHICLE_NAME = "vehicle_name";

    private int vehicleId;
    private int year;
    private YearMonth month; // null = vue "année"
    private final YearMonth currentMonth = YearMonth.now(ZoneId.of("Africa/Casablanca"));

    private TextView periodText;
    private TextView totalText;
    private TextView messageText;
    private ImageButton previousButton;
    private ImageButton nextButton;
    private ProgressBar progress;
    private final RowAdapter adapter = new RowAdapter();
    private Call<MileageReport> pendingCall;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reports);
        DemoBanner.attach(this);

        vehicleId = getIntent().getIntExtra(EXTRA_VEHICLE_ID, -1);
        year = currentMonth.getYear();

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setSubtitle(getIntent().getStringExtra(EXTRA_VEHICLE_NAME));
        toolbar.setNavigationOnClickListener(v -> goBack());

        periodText = findViewById(R.id.periodText);
        totalText = findViewById(R.id.totalText);
        messageText = findViewById(R.id.messageText);
        previousButton = findViewById(R.id.previousButton);
        nextButton = findViewById(R.id.nextButton);
        progress = findViewById(R.id.progress);
        RecyclerView list = findViewById(R.id.reportList);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);

        previousButton.setOnClickListener(v -> shift(-1));
        nextButton.setOnClickListener(v -> shift(1));
        // Retour : de la vue "mois" vers la vue "année", puis fermeture
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                goBack();
            }
        });
        load();
    }

    private void goBack() {
        if (month != null) {
            month = null;
            load();
        } else {
            finish();
        }
    }

    /** Année ou mois précédent / suivant (jamais dans le futur). */
    private void shift(int delta) {
        if (month == null) {
            year += delta;
        } else {
            month = month.plusMonths(delta);
        }
        load();
    }

    private void load() {
        boolean yearView = month == null;
        periodText.setText(yearView ? String.valueOf(year) : ReportFormat.month(month.toString(), locale()));
        nextButton.setEnabled(yearView ? year < currentMonth.getYear() : month.isBefore(currentMonth));
        nextButton.setAlpha(nextButton.isEnabled() ? 1f : 0.3f);
        totalText.setText("");
        messageText.setVisibility(View.GONE);
        adapter.setRows(new ArrayList<>(), yearView);
        progress.setVisibility(View.VISIBLE);

        if (pendingCall != null) {
            pendingCall.cancel();
        }
        pendingCall = yearView
                ? ApiClient.vehicles(this).monthlyReport(vehicleId, year)
                : ApiClient.vehicles(this).dailyReport(vehicleId, month.toString());
        pendingCall.enqueue(new Callback<MileageReport>() {
            @Override
            public void onResponse(@NonNull Call<MileageReport> call, @NonNull Response<MileageReport> response) {
                progress.setVisibility(View.GONE);
                MileageReport report = response.body();
                if (response.isSuccessful() && report != null) {
                    totalText.setText(getString(R.string.reports_total, km(report.totalKm),
                            ReportFormat.duration(report.totalDrivingMinutes)));
                    List<ReportRow> rows = yearView ? report.months : report.days;
                    // Plus récent en haut
                    List<ReportRow> reversed = new ArrayList<>(rows == null ? new ArrayList<>() : rows);
                    java.util.Collections.reverse(reversed);
                    adapter.setRows(reversed, yearView);
                } else {
                    String detail = ApiErrors.detail(response);
                    showMessage(detail != null ? detail : getString(R.string.error_server, response.code()));
                }
            }

            @Override
            public void onFailure(@NonNull Call<MileageReport> call, @NonNull Throwable t) {
                if (!call.isCanceled()) {
                    progress.setVisibility(View.GONE);
                    showMessage(getString(R.string.error_network_short));
                }
            }
        });
    }

    private void showMessage(String text) {
        messageText.setText(text);
        messageText.setVisibility(View.VISIBLE);
    }

    private Locale locale() {
        return getResources().getConfiguration().getLocales().get(0);
    }

    private String km(double value) {
        return getString(R.string.distance_km, PositionFormatter.oneDecimal(value, locale()));
    }

    @Override
    protected void onDestroy() {
        if (pendingCall != null) {
            pendingCall.cancel();
        }
        super.onDestroy();
    }

    /** Lignes du rapport (mois ou jours). */
    private class RowAdapter extends RecyclerView.Adapter<RowAdapter.Holder> {
        private final List<ReportRow> rows = new ArrayList<>();
        private boolean months;

        void setRows(List<ReportRow> newRows, boolean monthRows) {
            rows.clear();
            rows.addAll(newRows);
            months = monthRows;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_report, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            ReportRow row = rows.get(position);
            h.title.setText(months ? ReportFormat.month(row.month, locale()) : ReportFormat.day(row.date, locale()));
            h.value.setText(km(row.distanceKm));
            h.detail.setText(getString(R.string.reports_detail, ReportFormat.duration(row.drivingMinutes),
                    getString(R.string.speed_kmh, PositionFormatter.speedRounded(row.maxSpeedKmh))));
            if (months) {
                h.itemView.setOnClickListener(v -> {
                    month = YearMonth.parse(row.month);
                    load();
                });
            } else {
                h.itemView.setOnClickListener(null);
            }
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }

        class Holder extends RecyclerView.ViewHolder {
            final TextView title;
            final TextView value;
            final TextView detail;

            Holder(@NonNull View itemView) {
                super(itemView);
                title = itemView.findViewById(R.id.rowTitle);
                value = itemView.findViewById(R.id.rowValue);
                detail = itemView.findViewById(R.id.rowDetail);
            }
        }
    }
}
