package com.gpstracker.app.ui;

import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.Toast;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.ApiErrors;
import com.gpstracker.app.api.model.FuelSettings;
import com.gpstracker.app.api.model.Mileage;
import com.gpstracker.app.api.model.MileageReport;
import com.gpstracker.app.api.model.Vehicle;
import com.gpstracker.app.api.model.ReportRow;
import com.gpstracker.app.demo.DemoBanner;
import com.gpstracker.app.util.PositionFormatter;
import com.gpstracker.app.util.ReportFormat;
import com.gpstracker.app.util.StatsMath;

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
    private LinearLayout mileageRows;
    private Button fuelButton;
    private Double fuelL100;
    private Double fuelPrice;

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

        mileageRows = findViewById(R.id.mileageRows);
        fuelButton = findViewById(R.id.fuelButton);
        fuelButton.setOnClickListener(v -> editFuel());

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
        loadMileage();
    }

    // ---------- Bilan (jour / semaine / mois) ----------

    private void loadMileage() {
        ApiClient.vehicles(this).mileage(vehicleId).enqueue(new Callback<Mileage>() {
            @Override
            public void onResponse(@NonNull Call<Mileage> call, @NonNull Response<Mileage> response) {
                if (response.isSuccessful() && response.body() != null) {
                    showMileage(response.body());
                }
            }

            @Override
            public void onFailure(@NonNull Call<Mileage> call, @NonNull Throwable t) {
                // le rapport en dessous affiche déjà l'erreur réseau
            }
        });
    }

    private void showMileage(Mileage m) {
        fuelL100 = m.fuelConsumptionL100;
        fuelPrice = m.fuelPriceDh;
        if (fuelL100 == null) {
            fuelButton.setText(R.string.fuel_not_set);
        } else if (fuelPrice == null) {
            fuelButton.setText(getString(R.string.fuel_settings_no_price, decimal(fuelL100)));
        } else {
            fuelButton.setText(getString(R.string.fuel_settings, decimal(fuelL100), StatsMath.money(fuelPrice, locale())));
        }
        mileageRows.removeAllViews();
        if (m.periods == null) {
            return;
        }
        for (Mileage.Period p : m.periods) {
            int title;
            int versus;
            if ("week".equals(p.period)) {
                title = R.string.mileage_week;
                versus = R.string.mileage_vs_week;
            } else if ("month".equals(p.period)) {
                title = R.string.mileage_month;
                versus = R.string.mileage_vs_month;
            } else {
                title = R.string.mileage_day;
                versus = R.string.mileage_vs_day;
            }
            String value = km(p.distanceKm);
            if (p.fuelLiters != null) {
                value += " · " + fuel(p.fuelLiters, p.fuelCostDh);
            }
            String change = getString(R.string.mileage_change, StatsMath.change(p.changePercent, p.changeKm, locale()),
                    km(p.previousKm));
            addMileageRow(getString(title), value, getString(versus, change), p.changeKm);
        }
    }

    private void addMileageRow(String title, String value, String detail, double changeKm) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(4 * getResources().getDisplayMetrics().density);
        row.setPadding(0, pad, 0, pad);

        LinearLayout line = new LinearLayout(this);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        line.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextColor(ContextCompat.getColor(this, R.color.primary));
        v.setTypeface(v.getTypeface(), android.graphics.Typeface.BOLD);
        line.addView(v);
        row.addView(line);

        TextView d = new TextView(this);
        d.setText(detail);
        d.setTextSize(12);
        // Plus de km que la période précédente : orange ; moins : vert
        d.setTextColor(changeKm > 0 ? Color.parseColor("#E65100")
                : changeKm < 0 ? Color.parseColor("#2E7D32") : ContextCompat.getColor(this, R.color.text_secondary));
        row.addView(d);
        mileageRows.addView(row);
    }

    // ---------- Consommation estimée ----------

    private void editFuel() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        TextInputEditText consumption = decimalField(box, R.string.fuel_consumption_hint, fuelL100);
        TextInputEditText price = decimalField(box, R.string.fuel_price_hint, fuelPrice);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.fuel_dialog_title)
                .setView(box)
                .setPositiveButton(R.string.server_save, (d, w) -> saveFuel(
                        StatsMath.parseDecimal(text(consumption)), StatsMath.parseDecimal(text(price))))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private TextInputEditText decimalField(LinearLayout box, int hint, Double value) {
        TextInputLayout layout = new TextInputLayout(this);
        layout.setHint(getString(hint));
        TextInputEditText input = new TextInputEditText(layout.getContext());
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (value != null) {
            input.setText(decimal(value));
        }
        layout.addView(input);
        box.addView(layout);
        return input;
    }

    private void saveFuel(Double consumption, Double price) {
        boolean bad = (consumption != null && (consumption.isNaN() || consumption < 1 || consumption > 60))
                || (price != null && (price.isNaN() || price < 1 || price > 100));
        if (bad) {
            Toast.makeText(this, R.string.fuel_invalid, Toast.LENGTH_LONG).show();
            return;
        }
        ApiClient.vehicles(this).setFuel(vehicleId, new FuelSettings(consumption, price))
                .enqueue(new Callback<Vehicle>() {
                    @Override
                    public void onResponse(@NonNull Call<Vehicle> call, @NonNull Response<Vehicle> response) {
                        if (response.isSuccessful()) {
                            Toast.makeText(ReportsActivity.this, R.string.fuel_saved, Toast.LENGTH_SHORT).show();
                            loadMileage();
                            load(); // litres et DH dans les lignes
                        } else {
                            String detail = ApiErrors.detail(response);
                            Toast.makeText(ReportsActivity.this, detail != null ? detail
                                    : getString(R.string.error_server, response.code()), Toast.LENGTH_LONG).show();
                        }
                    }

                    @Override
                    public void onFailure(@NonNull Call<Vehicle> call, @NonNull Throwable t) {
                        Toast.makeText(ReportsActivity.this, R.string.error_network_short, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private String fuel(Double liters, Double cost) {
        return cost == null ? getString(R.string.fuel_liters_only, decimal(liters))
                : getString(R.string.fuel_value, decimal(liters), StatsMath.money(cost, locale()));
    }

    /** 6.5 -> "6,5" ; 8.0 -> "8". */
    private String decimal(double value) {
        if (value == Math.rint(value)) {
            return String.valueOf((long) value);
        }
        return PositionFormatter.oneDecimal(value, locale());
    }

    private static String text(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString();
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
                    String total = getString(R.string.reports_total, km(report.totalKm),
                            ReportFormat.duration(report.totalDrivingMinutes));
                    if (report.totalFuelLiters != null) {
                        total += "\n" + getString(R.string.reports_total_fuel,
                                fuel(report.totalFuelLiters, report.totalFuelCostDh));
                    }
                    totalText.setText(total);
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
            String detail = getString(R.string.reports_detail, ReportFormat.duration(row.drivingMinutes),
                    getString(R.string.speed_kmh, PositionFormatter.speedRounded(row.maxSpeedKmh)));
            if (row.fuelLiters != null) {
                detail = getString(R.string.reports_detail_fuel, detail, fuel(row.fuelLiters, row.fuelCostDh));
            }
            h.detail.setText(detail);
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
