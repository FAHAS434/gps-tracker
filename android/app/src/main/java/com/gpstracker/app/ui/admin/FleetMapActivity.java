package com.gpstracker.app.ui.admin;

import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.gpstracker.app.BuildConfig;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.model.FleetVehicle;
import com.gpstracker.app.util.PositionFormatter;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Admin : carte de TOUS les véhicules + état de chaque boîtier (en ligne, silencieux,
 * jamais émis...). Sert à vérifier qu'un boîtier qui vient d'être installé émet.
 */
public class FleetMapActivity extends AdminBaseActivity {

    private static final long REFRESH_MS = 30_000;
    private static final GeoPoint CASABLANCA = new GeoPoint(33.5731, -7.5898);
    static final int GREEN = Color.parseColor("#2E7D32");
    static final int ORANGE = Color.parseColor("#EF6C00");
    static final int RED = Color.parseColor("#C62828");

    private MapView map;
    private TextView summaryText;
    private final AdminRowAdapter adapter = new AdminRowAdapter();
    private final List<Marker> markers = new ArrayList<>();
    private boolean zoomed;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            load();
            handler.postDelayed(this, REFRESH_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        File osmBase = new File(getCacheDir(), "osmdroid");
        Configuration.getInstance().setUserAgentValue(BuildConfig.APPLICATION_ID);
        Configuration.getInstance().setOsmdroidBasePath(osmBase);
        Configuration.getInstance().setOsmdroidTileCache(new File(osmBase, "tiles"));

        setContentView(R.layout.activity_fleet_map);
        setupAdminScreen(R.string.admin_fleet);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.inflateMenu(R.menu.menu_fleet);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_refresh) {
                load();
                return true;
            }
            return false;
        });

        map = findViewById(R.id.map);
        map.setTileSource(TileSourceFactory.MAPNIK);
        map.setMultiTouchControls(true);
        map.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT);
        map.getController().setZoom(12.0);
        map.getController().setCenter(CASABLANCA);

        summaryText = findViewById(R.id.summaryText);
        RecyclerView list = findViewById(R.id.fleetList);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
    }

    private void load() {
        ApiClient.admin(this).fleet().enqueue(new Callback<List<FleetVehicle>>() {
            @Override
            public void onResponse(@NonNull Call<List<FleetVehicle>> call, @NonNull Response<List<FleetVehicle>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    show(response.body());
                } else {
                    summaryText.setText(getString(R.string.error_server, response.code()));
                }
            }

            @Override
            public void onFailure(@NonNull Call<List<FleetVehicle>> call, @NonNull Throwable t) {
                summaryText.setText(R.string.error_network_short);
            }
        });
    }

    private void show(List<FleetVehicle> fleet) {
        map.getOverlays().removeAll(markers);
        markers.clear();
        int online = 0;
        int stale = 0;
        int silent = 0;
        List<GeoPoint> points = new ArrayList<>();
        List<AdminRowAdapter.Row> rows = new ArrayList<>();

        for (FleetVehicle v : fleet) {
            int color = colorFor(v.status);
            if ("online".equals(v.status)) {
                online++;
            } else if ("stale".equals(v.status)) {
                stale++;
            } else {
                silent++;
            }
            AdminRowAdapter.Row row = new AdminRowAdapter.Row();
            row.title = v.name + " · " + v.plate;
            row.subtitle = v.ownerName + " · " + getString(R.string.imei_label, v.imei);
            row.detail = statusText(v);
            row.color = color;

            if (v.latitude != null && v.longitude != null) {
                GeoPoint point = new GeoPoint(v.latitude, v.longitude);
                points.add(point);
                Marker marker = new Marker(map);
                marker.setPosition(point);
                marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
                marker.setTitle(v.name + " · " + v.plate);
                marker.setSnippet(statusText(v));
                Drawable icon = ContextCompat.getDrawable(this, R.drawable.ic_place);
                if (icon != null) {
                    icon = DrawableCompat.wrap(icon).mutate();
                    DrawableCompat.setTint(icon, color);
                    marker.setIcon(icon);
                }
                map.getOverlays().add(marker);
                markers.add(marker);
                row.onClick = () -> {
                    map.getController().animateTo(point);
                    map.getController().setZoom(16.0);
                    marker.showInfoWindow();
                };
            }
            rows.add(row);
        }
        adapter.setRows(rows);
        summaryText.setText(getString(R.string.admin_fleet_summary, online, stale, silent));

        if (!zoomed && points.size() > 1) {
            zoomed = true;
            BoundingBox box = BoundingBox.fromGeoPoints(points);
            map.post(() -> map.zoomToBoundingBox(box, false, 100));
        } else if (!zoomed && points.size() == 1) {
            zoomed = true;
            map.getController().setCenter(points.get(0));
        }
        map.invalidate();
    }

    static int colorFor(String status) {
        if ("online".equals(status)) {
            return GREEN;
        }
        if ("stale".equals(status)) {
            return ORANGE;
        }
        return RED;
    }

    private String statusText(FleetVehicle v) {
        String status = v.status == null ? "" : v.status;
        switch (status) {
            case "online":
                return getString(R.string.admin_fleet_online, speed(v));
            case "stale":
                return getString(R.string.admin_fleet_stale, ago(v.minutesAgo == null ? 0 : v.minutesAgo));
            case "no_position":
                return getString(R.string.admin_fleet_never);
            case "unknown_device":
                return getString(R.string.admin_fleet_unknown);
            default:
                return getString(R.string.admin_fleet_error);
        }
    }

    private String speed(FleetVehicle v) {
        return getString(R.string.speed_kmh, PositionFormatter.speedRounded(v.speedKmh == null ? 0 : v.speedKmh));
    }

    private String ago(int minutes) {
        if (minutes < 60) {
            return getResources().getQuantityString(R.plurals.minutes_ago, minutes, minutes);
        }
        if (minutes < 24 * 60) {
            int h = minutes / 60;
            return getResources().getQuantityString(R.plurals.hours_ago, h, h);
        }
        int d = minutes / (24 * 60);
        return getResources().getQuantityString(R.plurals.days_ago, d, d);
    }

    @Override
    protected void onResume() {
        super.onResume();
        map.onResume();
        handler.post(refresh);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresh);
        map.onPause();
        super.onPause();
    }
}
