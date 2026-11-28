package com.gpstracker.app.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.ApiErrors;
import com.gpstracker.app.api.model.SpeedDay;
import com.gpstracker.app.demo.DemoBanner;
import com.gpstracker.app.util.PositionFormatter;
import com.gpstracker.app.util.ReportFormat;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Vitesse de la journée (GET /vehicles/{id}/speed?date=) : graphique, max, dépassements. */
public class SpeedActivity extends AppCompatActivity {

    public static final String EXTRA_VEHICLE_ID = "vehicle_id";
    public static final String EXTRA_VEHICLE_NAME = "vehicle_name";

    private int vehicleId;
    private LocalDate day = LocalDate.now();
    private TextView dayText;
    private TextView maxText;
    private TextView limitText;
    private TextView touchText;
    private TextView overspeedsText;
    private TextView messageText;
    private ImageButton nextButton;
    private ProgressBar progress;
    private SpeedChartView chart;
    private SpeedDay data;
    private Call<SpeedDay> pendingCall;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_speed);
        DemoBanner.attach(this);
        vehicleId = getIntent().getIntExtra(EXTRA_VEHICLE_ID, -1);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setSubtitle(getIntent().getStringExtra(EXTRA_VEHICLE_NAME));
        toolbar.setNavigationOnClickListener(v -> finish());

        dayText = findViewById(R.id.dayText);
        maxText = findViewById(R.id.maxText);
        limitText = findViewById(R.id.limitText);
        touchText = findViewById(R.id.touchText);
        overspeedsText = findViewById(R.id.overspeedsText);
        messageText = findViewById(R.id.messageText);
        progress = findViewById(R.id.progress);
        nextButton = findViewById(R.id.nextButton);
        chart = findViewById(R.id.chart);
        chart.setOnPointListener(this::showPoint);
        findViewById(R.id.previousButton).setOnClickListener(v -> shift(-1));
        nextButton.setOnClickListener(v -> shift(1));
        load();
    }

    private void shift(int delta) {
        LocalDate target = day.plusDays(delta);
        if (!target.isAfter(LocalDate.now())) {
            day = target;
            load();
        }
    }

    private void load() {
        dayText.setText(ReportFormat.day(day.toString(), locale()));
        nextButton.setEnabled(day.isBefore(LocalDate.now()));
        nextButton.setAlpha(nextButton.isEnabled() ? 1f : 0.3f);
        messageText.setVisibility(View.GONE);
        touchText.setText("");
        progress.setVisibility(View.VISIBLE);
        if (pendingCall != null) {
            pendingCall.cancel();
        }
        pendingCall = ApiClient.vehicles(this).speed(vehicleId, day.toString());
        pendingCall.enqueue(new Callback<SpeedDay>() {
            @Override
            public void onResponse(@NonNull Call<SpeedDay> call, @NonNull Response<SpeedDay> response) {
                progress.setVisibility(View.GONE);
                if (response.isSuccessful() && response.body() != null) {
                    show(response.body());
                } else {
                    String detail = ApiErrors.detail(response);
                    showMessage(detail != null ? detail : getString(R.string.error_server, response.code()));
                }
            }

            @Override
            public void onFailure(@NonNull Call<SpeedDay> call, @NonNull Throwable t) {
                if (!call.isCanceled()) {
                    progress.setVisibility(View.GONE);
                    showMessage(getString(R.string.error_network_short));
                }
            }
        });
    }

    private void show(SpeedDay d) {
        data = d;
        List<SpeedDay.Point> points = d.points;
        int n = points == null ? 0 : points.size();
        float[] minutes = new float[n];
        float[] speeds = new float[n];
        for (int i = 0; i < n; i++) {
            minutes[i] = minuteOfDay(points.get(i).time);
            speeds[i] = (float) points.get(i).speedKmh;
        }
        chart.setData(minutes, speeds, d.speedLimitKmh);

        maxText.setText(d.maxSpeedAt == null ? getString(R.string.speed_max_none)
                : getString(R.string.speed_max, speed(d.maxSpeedKmh), time(d.maxSpeedAt)));
        limitText.setText(d.speedLimitKmh == null ? getString(R.string.speed_no_limit)
                : getString(R.string.speed_limit, speed(d.speedLimitKmh)));

        StringBuilder sb = new StringBuilder();
        if (d.speedLimitKmh == null) {
            sb.append(getString(R.string.speed_no_limit));
        } else if (d.overspeeds == null || d.overspeeds.isEmpty()) {
            sb.append(getString(R.string.speed_overspeeds_none));
        } else {
            for (SpeedDay.Overspeed o : d.overspeeds) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append("● ").append(getString(R.string.speed_overspeed_line, time(o.start), time(o.end),
                        getString(R.string.duration_minutes, o.durationMinutes), speed(o.maxSpeedKmh)));
            }
        }
        overspeedsText.setText(sb.toString());
    }

    private void showPoint(int index) {
        if (data != null && data.points != null && index < data.points.size()) {
            SpeedDay.Point p = data.points.get(index);
            touchText.setText(getString(R.string.speed_touch_value, time(p.time), speed(p.speedKmh)));
        }
    }

    private static float minuteOfDay(String iso) {
        try {
            ZonedDateTime t = OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault());
            return t.getHour() * 60 + t.getMinute() + t.getSecond() / 60f;
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private String speed(double kmh) {
        return getString(R.string.speed_kmh, PositionFormatter.speedRounded(kmh));
    }

    private String time(String iso) {
        return PositionFormatter.time(iso, ZoneId.systemDefault());
    }

    private void showMessage(String text) {
        messageText.setText(text);
        messageText.setVisibility(View.VISIBLE);
    }

    private Locale locale() {
        return getResources().getConfiguration().getLocales().get(0);
    }

    @Override
    protected void onDestroy() {
        if (pendingCall != null) {
            pendingCall.cancel();
        }
        super.onDestroy();
    }
}
