package com.gpstracker.app.ui;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.gpstracker.app.BuildConfig;
import com.gpstracker.app.R;
import com.gpstracker.app.demo.DemoBanner;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.model.Position;
import com.gpstracker.app.api.model.VehicleHistory;
import com.gpstracker.app.api.model.VehiclePosition;
import com.gpstracker.app.auth.TokenManager;
import com.gpstracker.app.config.ServerConfig;
import com.gpstracker.app.util.PositionFormatter;

import org.osmdroid.config.Configuration;
import org.osmdroid.events.MapEventsReceiver;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.MapEventsOverlay;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polyline;

import java.io.File;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Carte OpenStreetMap (osmdroid, sans clé API) d'un véhicule :
 * - trajet du jour (GET /vehicles/{id}/history?date=aujourd'hui) en bleu
 * - position actuelle (GET /vehicles/{id}/position), rafraîchie toutes les 30 s
 */
public class MapActivity extends AppCompatActivity {

    public static final String EXTRA_VEHICLE_ID = "vehicle_id";
    public static final String EXTRA_VEHICLE_NAME = "vehicle_name";
    public static final String EXTRA_VEHICLE_PLATE = "vehicle_plate";

    private static final long REFRESH_MS = 30_000;
    private static final double DEFAULT_ZOOM = 15.0;
    /** Centre de Casablanca, affiché avant la première position. */
    private static final GeoPoint CASABLANCA = new GeoPoint(33.5731, -7.5898);

    private int vehicleId;
    private MapView map;
    private Polyline track;
    private Marker marker;
    private TextView statusText;
    private TextView detailText;
    private ProgressBar progress;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refreshTask = new Runnable() {
        @Override
        public void run() {
            loadPosition();
            handler.postDelayed(this, REFRESH_MS);
        }
    };

    private ZoneController zones;
    private EngineController engine;
    private Call<VehicleHistory> historyCall;
    private Call<VehiclePosition> positionCall;
    private String lastUpdateText;
    private boolean firstPosition = true;
    private boolean historyZoomed = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // osmdroid : identifiant de l'app (exigé par les serveurs OpenStreetMap)
        // et cache des tuiles dans le dossier privé de l'app (aucune permission nécessaire)
        File osmBase = new File(getCacheDir(), "osmdroid");
        Configuration.getInstance().setUserAgentValue(BuildConfig.APPLICATION_ID);
        Configuration.getInstance().setOsmdroidBasePath(osmBase);
        Configuration.getInstance().setOsmdroidTileCache(new File(osmBase, "tiles"));

        setContentView(R.layout.activity_map);
        DemoBanner.attach(this);

        vehicleId = getIntent().getIntExtra(EXTRA_VEHICLE_ID, -1);
        String name = getIntent().getStringExtra(EXTRA_VEHICLE_NAME);
        String plate = getIntent().getStringExtra(EXTRA_VEHICLE_PLATE);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setTitle(name);
        toolbar.setSubtitle(plate);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.inflateMenu(R.menu.menu_map);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_zones) {
                zones.showList();
                return true;
            }
            if (item.getItemId() == R.id.action_reports) {
                Intent reports = new Intent(this, ReportsActivity.class);
                reports.putExtra(ReportsActivity.EXTRA_VEHICLE_ID, vehicleId);
                reports.putExtra(ReportsActivity.EXTRA_VEHICLE_NAME, name);
                startActivity(reports);
                return true;
            }
            if (item.getItemId() == R.id.action_share) {
                new ShareController(this, vehicleId, name).start();
                return true;
            }
            return false;
        });

        statusText = findViewById(R.id.statusText);
        detailText = findViewById(R.id.detailText);
        progress = findViewById(R.id.progress);

        map = findViewById(R.id.map);
        map.setTileSource(TileSourceFactory.MAPNIK);
        map.setMultiTouchControls(true);
        map.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT);
        map.getController().setZoom(DEFAULT_ZOOM);
        map.getController().setCenter(CASABLANCA);

        // Appui long sur la carte = créer une zone (overlay en 1er : reçoit les gestes
        // que les autres éléments n'ont pas utilisés)
        map.getOverlays().add(new MapEventsOverlay(new MapEventsReceiver() {
            @Override
            public boolean singleTapConfirmedHelper(GeoPoint p) {
                return false;
            }

            @Override
            public boolean longPressHelper(GeoPoint p) {
                zones.showCreateDialog(p);
                return true;
            }
        }));
        zones = new ZoneController(this, map, vehicleId);
        engine = new EngineController(this, vehicleId, name, plate, findViewById(R.id.engineButton));

        // Trajet du jour
        track = new Polyline(map);
        track.getOutlinePaint().setColor(Color.parseColor("#1565C0"));
        track.getOutlinePaint().setStrokeWidth(10f);
        map.getOverlays().add(track);

        // Position actuelle
        marker = new Marker(map);
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        marker.setTitle(name);
        map.getOverlays().add(marker);

        loadHistory();
        zones.load();
        engine.load();
    }

    private void loadHistory() {
        progress.setVisibility(View.VISIBLE);
        String today = LocalDate.now().toString(); // format YYYY-MM-DD
        historyCall = ApiClient.vehicles(this).history(vehicleId, today);
        historyCall.enqueue(new Callback<VehicleHistory>() {
            @Override
            public void onResponse(@NonNull Call<VehicleHistory> call,
                                   @NonNull Response<VehicleHistory> response) {
                progress.setVisibility(View.GONE);
                VehicleHistory history = response.body();
                if (response.isSuccessful() && history != null && history.positions != null) {
                    showHistory(history.positions);
                } else {
                    handleError(response.code());
                }
            }

            @Override
            public void onFailure(@NonNull Call<VehicleHistory> call, @NonNull Throwable t) {
                if (!call.isCanceled()) {
                    progress.setVisibility(View.GONE);
                    statusText.setText(getString(R.string.error_network, ServerConfig.getBaseUrl(MapActivity.this)));
                }
            }
        });
    }

    private void showHistory(List<Position> positions) {
        List<GeoPoint> points = new ArrayList<>();
        for (Position p : positions) {
            points.add(new GeoPoint(p.latitude, p.longitude));
        }
        track.setPoints(points);

        // Cadrer la carte sur tout le trajet (après que la carte ait sa taille)
        if (hasDistinctPoints(points)) {
            historyZoomed = true;
            BoundingBox box = BoundingBox.fromGeoPoints(points);
            map.post(() -> map.zoomToBoundingBox(box, false, 80));
        }
        map.invalidate();
        updateDistance();
    }

    private void loadPosition() {
        positionCall = ApiClient.vehicles(this).position(vehicleId);
        positionCall.enqueue(new Callback<VehiclePosition>() {
            @Override
            public void onResponse(@NonNull Call<VehiclePosition> call,
                                   @NonNull Response<VehiclePosition> response) {
                VehiclePosition pos = response.body();
                if (response.isSuccessful() && pos != null) {
                    showPosition(pos);
                } else {
                    handleError(response.code());
                }
            }

            @Override
            public void onFailure(@NonNull Call<VehiclePosition> call, @NonNull Throwable t) {
                if (!call.isCanceled()) {
                    statusText.setText(getString(R.string.error_network, ServerConfig.getBaseUrl(MapActivity.this)));
                }
            }
        });
    }

    private void showPosition(VehiclePosition pos) {
        GeoPoint point = new GeoPoint(pos.latitude, pos.longitude);
        marker.setPosition(point);
        marker.setSnippet(speedText(pos.speedKmh));

        // Prolonger le trajet avec la nouvelle position
        track.addPoint(point);

        // Sans historique (début de journée), on centre sur la position
        if (firstPosition && !historyZoomed) {
            map.getController().setCenter(point);
        }
        firstPosition = false;

        String state = pos.moving
                ? getString(R.string.status_moving, speedText(pos.speedKmh))
                : getString(R.string.status_stopped);
        if (pos.simulated) {
            state += " · " + getString(R.string.simulated);
        }
        statusText.setText(state);
        lastUpdateText = getString(R.string.last_update,
                PositionFormatter.time(pos.timestamp, ZoneId.systemDefault()),
                agoText(PositionFormatter.minutesAgo(pos.timestamp, OffsetDateTime.now())));
        updateDistance();
        map.invalidate();
    }

    /** Ligne de détails : heure de la dernière position + distance parcourue aujourd'hui. */
    private void updateDistance() {
        List<GeoPoint> points = track.getActualPoints();
        double[][] coords = new double[points.size()][];
        for (int i = 0; i < points.size(); i++) {
            coords[i] = new double[]{points.get(i).getLatitude(), points.get(i).getLongitude()};
        }
        String km = PositionFormatter.oneDecimal(PositionFormatter.distanceKm(coords), currentLocale());
        String distance = getString(R.string.distance_today, getString(R.string.distance_km, km));
        detailText.setText(lastUpdateText == null ? distance : lastUpdateText + "\n" + distance);
    }

    private String speedText(double speedKmh) {
        return getString(R.string.speed_kmh, PositionFormatter.speedRounded(speedKmh));
    }

    /** "à l'instant", "il y a 5 min", "منذ دقيقتين"... (pluriels gérés par Android). */
    private String agoText(long minutes) {
        if (minutes < 0) {
            return "";
        }
        if (minutes < 1) {
            return getString(R.string.time_just_now);
        }
        if (minutes < 60) {
            int n = (int) minutes;
            return getResources().getQuantityString(R.plurals.minutes_ago, n, n);
        }
        if (minutes < 24 * 60) {
            int n = (int) (minutes / 60);
            return getResources().getQuantityString(R.plurals.hours_ago, n, n);
        }
        int n = (int) (minutes / (24 * 60));
        return getResources().getQuantityString(R.plurals.days_ago, n, n);
    }

    private Locale currentLocale() {
        return getResources().getConfiguration().getLocales().get(0);
    }

    private static boolean hasDistinctPoints(List<GeoPoint> points) {
        for (GeoPoint p : points) {
            if (p.getLatitude() != points.get(0).getLatitude()
                    || p.getLongitude() != points.get(0).getLongitude()) {
                return true;
            }
        }
        return false;
    }

    private void handleError(int code) {
        if (code == 401) {
            // Session expirée : retour à la connexion
            new TokenManager(this).clear();
            Intent intent = new Intent(this, LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        } else if (code == 404) {
            statusText.setText(R.string.error_vehicle_not_found);
        } else if (code == 503) {
            statusText.setText(R.string.error_positions_unavailable);
        } else {
            statusText.setText(getString(R.string.error_server, code));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        map.onResume();
        handler.post(refreshTask); // position tout de suite, puis toutes les 30 s
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refreshTask);
        map.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (historyCall != null) {
            historyCall.cancel();
        }
        if (positionCall != null) {
            positionCall.cancel();
        }
        super.onDestroy();
    }
}
