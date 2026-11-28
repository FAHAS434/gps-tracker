package com.gpstracker.app.ui;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.gpstracker.app.BuildConfig;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.model.DayTrips;
import com.gpstracker.app.api.model.Position;
import com.gpstracker.app.api.model.VehicleHistory;
import com.gpstracker.app.api.model.VehicleStatus;
import com.gpstracker.app.auth.TokenManager;
import com.gpstracker.app.config.ServerConfig;
import com.gpstracker.app.demo.DemoBanner;
import com.gpstracker.app.util.PositionFormatter;
import com.gpstracker.app.util.TripTimeline;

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
 * Écran véhicule : carte OpenStreetMap (osmdroid, sans clé API) + panneau du bas qui glisse.
 * - Maintenant : état, adresse, contact, durée d'arrêt (GET /vehicles/{id}/status, toutes les 30 s)
 * - Relecture : Play/Pause + curseur, la flèche avance sur le trajet avec l'heure et la vitesse
 * - Aujourd'hui : km, conduite, vitesse max, arrêts (GET /vehicles/{id}/trips)
 * - Trajets du jour : clic = le trajet s'affiche seul sur la carte
 * - Boîtier : batterie, signal GPS/GSM, dernière communication
 */
public class MapActivity extends AppCompatActivity {

    public static final String EXTRA_VEHICLE_ID = "vehicle_id";
    public static final String EXTRA_VEHICLE_NAME = "vehicle_name";
    public static final String EXTRA_VEHICLE_PLATE = "vehicle_plate";
    /** Ouvert depuis la notification du Mode Garde (et action demandée). */
    public static final String EXTRA_FROM_GUARD = "from_guard";
    public static final String EXTRA_ACTION = "action";
    public static final String ACTION_ENGINE_STOP = "engine_stop";

    private static final long REFRESH_MS = 30_000;
    /** Résumé + trajets rechargés toutes les 10 actualisations (5 min). */
    private static final int TRIPS_EVERY = 10;
    private static final long REPLAY_FRAME_MS = 100;
    /** Une relecture dure au plus ~300 images (30 s), quelle que soit sa longueur. */
    private static final int REPLAY_MAX_FRAMES = 300;
    private static final double DEFAULT_ZOOM = 15.0;
    /** Centre de Casablanca, affiché avant la première position. */
    private static final GeoPoint CASABLANCA = new GeoPoint(33.5731, -7.5898);

    private int vehicleId;
    private MapView map;
    private Polyline track;
    private Marker liveMarker;
    private Marker replayMarker;
    private Marker startMarker;
    private Marker endMarker;

    private TextView statusText;
    private TextView addressText;
    private TextView detailText;
    private TextView replayText;
    private ImageButton playButton;
    private SeekBar replaySeek;
    private View showAllButton;
    private TextView tripsEmpty;
    private LinearLayout deviceRows;
    private ProgressBar progress;
    private BottomSheetBehavior<View> sheet;
    private TripAdapter tripAdapter;

    /** Tous les points de la journée et leurs heures (même ordre). */
    private final List<Position> dayPoints = new ArrayList<>();
    private final List<String> dayTimes = new ArrayList<>();
    /** Plage affichée sur la carte (indices inclus dans dayPoints). */
    private int rangeFrom = 0;
    private int rangeTo = -1;
    private int selectedTrip = -1;
    private int replayIndex = 0;
    private boolean playing = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private int refreshCount = 0;
    private final Runnable refreshTask = new Runnable() {
        @Override
        public void run() {
            loadStatus();
            if (guard != null) {
                guard.load(); // Mode Garde : alerte dès qu'il se déclenche (app ouverte)
            }
            refreshCount++;
            if (refreshCount % TRIPS_EVERY == 0) {
                loadTrips();
            }
            handler.postDelayed(this, REFRESH_MS);
        }
    };
    private final Runnable replayTask = new Runnable() {
        @Override
        public void run() {
            int size = rangeSize();
            replayIndex = Math.min(size - 1, replayIndex + TripTimeline.step(size, REPLAY_MAX_FRAMES));
            showReplayAt(replayIndex, true);
            if (replayIndex >= size - 1) {
                setPlaying(false);
            } else {
                handler.postDelayed(this, REPLAY_FRAME_MS);
            }
        }
    };

    private ZoneController zones;
    private EngineController engine;
    private ListenController listen;
    private GuardController guard;
    private Call<VehicleHistory> historyCall;
    private Call<DayTrips> tripsCall;
    private Call<VehicleStatus> statusCall;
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
            if (item.getItemId() == R.id.action_speed) {
                Intent speed = new Intent(this, SpeedActivity.class);
                speed.putExtra(SpeedActivity.EXTRA_VEHICLE_ID, vehicleId);
                speed.putExtra(SpeedActivity.EXTRA_VEHICLE_NAME, name);
                startActivity(speed);
                return true;
            }
            if (item.getItemId() == R.id.action_share) {
                new ShareController(this, vehicleId, name).start();
                return true;
            }
            return false;
        });

        statusText = findViewById(R.id.statusText);
        addressText = findViewById(R.id.addressText);
        detailText = findViewById(R.id.detailText);
        replayText = findViewById(R.id.replayText);
        playButton = findViewById(R.id.playButton);
        replaySeek = findViewById(R.id.replaySeek);
        showAllButton = findViewById(R.id.showAllButton);
        tripsEmpty = findViewById(R.id.tripsEmpty);
        deviceRows = findViewById(R.id.deviceRows);
        progress = findViewById(R.id.progress);
        sheet = BottomSheetBehavior.from(findViewById(R.id.sheet));

        setupMap(name);
        setupReplay();
        setupTrips();
        showDevice(null);

        zones = new ZoneController(this, map, vehicleId);
        engine = new EngineController(this, vehicleId, name, plate, findViewById(R.id.engineButton));
        listen = new ListenController(this, vehicleId, findViewById(R.id.listenButton));
        guard = new GuardController(this, vehicleId, findViewById(R.id.guardButton), new GuardController.Actions() {
            @Override
            public void showOnMap(double latitude, double longitude) {
                sheet.setState(BottomSheetBehavior.STATE_COLLAPSED);
                map.getController().setZoom(17.0);
                map.getController().animateTo(new GeoPoint(latitude, longitude));
            }

            @Override
            public void stopEngine() {
                engine.requestStop();
            }
        });

        loadHistory();
        loadTrips();
        zones.load();
        engine.load();
        listen.load();

        // Bouton "Couper le moteur" de la notification du Mode Garde : double confirmation ici
        if (ACTION_ENGINE_STOP.equals(getIntent().getStringExtra(EXTRA_ACTION))) {
            getIntent().removeExtra(EXTRA_ACTION); // pas de nouvelle demande après rotation
            map.post(() -> engine.requestStop());
        }
    }

    // ------------------------------------------------------------------ carte

    private void setupMap(String name) {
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

        // Trajet (journée entière ou trajet sélectionné)
        track = new Polyline(map);
        track.getOutlinePaint().setColor(Color.parseColor("#1565C0"));
        track.getOutlinePaint().setStrokeWidth(10f);
        map.getOverlays().add(track);

        // Départ (vert) / arrivée (rouge) du trajet sélectionné
        startMarker = pin("#2E7D32");
        endMarker = pin("#C62828");

        // Position actuelle
        liveMarker = new Marker(map);
        liveMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        liveMarker.setTitle(name);
        map.getOverlays().add(liveMarker);

        // Flèche de la relecture (tournée selon le cap)
        replayMarker = new Marker(map);
        replayMarker.setIcon(ContextCompat.getDrawable(this, R.drawable.ic_navigation));
        replayMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
        replayMarker.setFlat(true);
        replayMarker.setOnMarkerClickListener((m, mapView) -> true); // pas de bulle
        replayMarker.setVisible(false);
        map.getOverlays().add(replayMarker);
    }

    private Marker pin(String color) {
        Marker m = new Marker(map);
        Drawable icon = ContextCompat.getDrawable(this, R.drawable.ic_place);
        if (icon != null) {
            icon = icon.mutate();
            icon.setTint(Color.parseColor(color));
            m.setIcon(icon);
        }
        m.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        m.setVisible(false);
        map.getOverlays().add(m);
        return m;
    }

    /** Cadre la carte sur des points, en laissant de la place en bas pour le panneau. */
    private void zoomTo(List<GeoPoint> points) {
        if (!hasDistinctPoints(points)) {
            if (!points.isEmpty()) {
                map.getController().setCenter(points.get(0));
            }
            return;
        }
        BoundingBox box = BoundingBox.fromGeoPoints(points);
        double height = box.getLatNorth() - box.getLatSouth();
        // Le panneau replié couvre ~1/3 du bas de la carte : on agrandit la zone vers le sud
        BoundingBox padded = new BoundingBox(box.getLatNorth() + height * 0.1, box.getLonEast(),
                box.getLatSouth() - height * 0.7, box.getLonWest());
        map.post(() -> map.zoomToBoundingBox(padded, true, 60));
    }

    // ------------------------------------------------------------------ journée / plage affichée

    private void loadHistory() {
        progress.setVisibility(View.VISIBLE);
        historyCall = ApiClient.vehicles(this).history(vehicleId, today());
        historyCall.enqueue(new Callback<VehicleHistory>() {
            @Override
            public void onResponse(@NonNull Call<VehicleHistory> call,
                                   @NonNull Response<VehicleHistory> response) {
                progress.setVisibility(View.GONE);
                VehicleHistory history = response.body();
                if (response.isSuccessful() && history != null && history.positions != null) {
                    setDayPoints(history.positions);
                } else {
                    handleError(response.code());
                }
            }

            @Override
            public void onFailure(@NonNull Call<VehicleHistory> call, @NonNull Throwable t) {
                if (!call.isCanceled()) {
                    progress.setVisibility(View.GONE);
                    networkError();
                }
            }
        });
    }

    private void setDayPoints(List<Position> positions) {
        dayPoints.clear();
        dayTimes.clear();
        for (Position p : positions) {
            dayPoints.add(p);
            dayTimes.add(p.timestamp);
        }
        if (selectedTrip >= 0 && selectedTrip < tripAdapter.getItemCount()) {
            selectTrip(selectedTrip);
        } else {
            showRange(0, dayPoints.size() - 1, true);
            historyZoomed = hasDistinctPoints(track.getActualPoints());
        }
    }

    /** Affiche les points [from, to] sur la carte et remet la relecture au début. */
    private void showRange(int from, int to, boolean zoom) {
        setPlaying(false);
        rangeFrom = Math.max(0, from);
        rangeTo = Math.min(dayPoints.size() - 1, to);
        List<GeoPoint> points = new ArrayList<>();
        for (int i = rangeFrom; i <= rangeTo; i++) {
            points.add(geo(dayPoints.get(i)));
        }
        track.setPoints(points);
        replayIndex = 0;
        replaySeek.setMax(Math.max(0, rangeSize() - 1));
        replaySeek.setProgress(0);
        hideReplay();
        if (zoom) {
            zoomTo(points);
        }
        map.invalidate();
    }

    private int rangeSize() {
        return Math.max(0, rangeTo - rangeFrom + 1);
    }

    // ------------------------------------------------------------------ trajets + résumé

    private void setupTrips() {
        tripAdapter = new TripAdapter(new TripAdapter.Formatter() {
            @Override
            public String times(DayTrips.Trip trip) {
                String start = trip.start == null ? "" : time(trip.start.time);
                String end = trip.ongoing || trip.end == null
                        ? getString(R.string.trip_ongoing) : time(trip.end.time);
                return getString(R.string.trip_route, start, end);
            }

            @Override
            public String from(DayTrips.Trip trip) {
                return address(trip.start == null ? null : trip.start.address);
            }

            @Override
            public String to(DayTrips.Trip trip) {
                return address(trip.end == null ? null : trip.end.address);
            }

            @Override
            public String details(DayTrips.Trip trip) {
                return getString(R.string.trip_details, duration(trip.durationMinutes),
                        km(trip.distanceKm), speedText(trip.maxSpeedKmh));
            }
        }, this::selectTrip);
        RecyclerView list = findViewById(R.id.tripsList);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(tripAdapter);
        showAllButton.setOnClickListener(v -> showAllDay());

        setTileLabel(R.id.tileDistance, R.string.today_distance);
        setTileLabel(R.id.tileDriving, R.string.today_driving);
        setTileLabel(R.id.tileMaxSpeed, R.string.today_max_speed);
        setTileLabel(R.id.tileStops, R.string.today_stops);
    }

    private void loadTrips() {
        tripsCall = ApiClient.vehicles(this).trips(vehicleId, today());
        tripsCall.enqueue(new Callback<DayTrips>() {
            @Override
            public void onResponse(@NonNull Call<DayTrips> call, @NonNull Response<DayTrips> response) {
                DayTrips day = response.body();
                if (response.isSuccessful() && day != null) {
                    showTrips(day);
                } else if (response.code() == 401) {
                    handleError(401);
                }
            }

            @Override
            public void onFailure(@NonNull Call<DayTrips> call, @NonNull Throwable t) {
                // L'état et la carte affichent déjà l'erreur réseau
            }
        });
    }

    private void showTrips(DayTrips day) {
        if (day.summary != null) {
            setTileValue(R.id.tileDistance, getString(R.string.distance_km, km(day.summary.distanceKm)));
            setTileValue(R.id.tileDriving, duration(day.summary.drivingMinutes));
            setTileValue(R.id.tileMaxSpeed, speedText(day.summary.maxSpeedKmh));
            setTileValue(R.id.tileStops, String.valueOf(day.summary.stops));
        }
        List<DayTrips.Trip> trips = day.trips == null ? new ArrayList<>() : day.trips;
        // Ne pas perdre le trajet affiché lors d'un rechargement
        if (selectedTrip >= trips.size()) {
            selectedTrip = -1;
            showAllButton.setVisibility(View.GONE);
        }
        tripAdapter.setTrips(trips);
        tripAdapter.setSelected(selectedTrip);
        tripsEmpty.setVisibility(trips.isEmpty() ? View.VISIBLE : View.GONE);
    }

    /** Clic sur un trajet : il s'affiche seul sur la carte, prêt à être relu. */
    private void selectTrip(int index) {
        DayTrips.Trip trip = tripAdapter.get(index);
        if (trip.start == null || trip.end == null) {
            return;
        }
        int[] range = TripTimeline.range(dayTimes, trip.start.time, trip.end.time);
        selectedTrip = index;
        tripAdapter.setSelected(index);
        showAllButton.setVisibility(View.VISIBLE);
        if (range != null) {
            showRange(range[0], range[1], true);
        } else {
            showRange(0, -1, false);
        }
        startMarker.setPosition(new GeoPoint(trip.start.latitude, trip.start.longitude));
        startMarker.setTitle(address(trip.start.address));
        startMarker.setSnippet(time(trip.start.time));
        startMarker.setVisible(true);
        endMarker.setPosition(new GeoPoint(trip.end.latitude, trip.end.longitude));
        endMarker.setTitle(address(trip.end.address));
        endMarker.setSnippet(trip.ongoing ? getString(R.string.trip_ongoing) : time(trip.end.time));
        endMarker.setVisible(!trip.ongoing);
        replayText.setText(R.string.trip_selected);
        // Replier le panneau pour bien voir le trajet
        sheet.setState(BottomSheetBehavior.STATE_COLLAPSED);
        map.invalidate();
    }

    private void showAllDay() {
        selectedTrip = -1;
        tripAdapter.setSelected(-1);
        showAllButton.setVisibility(View.GONE);
        startMarker.setVisible(false);
        endMarker.setVisible(false);
        showRange(0, dayPoints.size() - 1, true);
        replayText.setText(R.string.replay_hint);
    }

    private void setTileLabel(int tileId, int labelRes) {
        View tile = findViewById(tileId);
        ((TextView) tile.findViewById(R.id.tileLabel)).setText(labelRes);
    }

    private void setTileValue(int tileId, String value) {
        View tile = findViewById(tileId);
        ((TextView) tile.findViewById(R.id.tileValue)).setText(value);
    }

    // ------------------------------------------------------------------ relecture

    private void setupReplay() {
        playButton.setOnClickListener(v -> setPlaying(!playing));
        replaySeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int value, boolean fromUser) {
                if (fromUser) {
                    replayIndex = value;
                    showReplayAt(value, false);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                setPlaying(false);
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
    }

    private void setPlaying(boolean play) {
        if (play && rangeSize() < 2) {
            return;
        }
        handler.removeCallbacks(replayTask);
        playing = play;
        playButton.setImageResource(play ? R.drawable.ic_pause : R.drawable.ic_play);
        playButton.setContentDescription(getString(play ? R.string.replay_pause : R.string.replay_play));
        if (play) {
            if (replayIndex >= rangeSize() - 1) {
                replayIndex = 0; // relecture terminée : on recommence
            }
            showReplayAt(replayIndex, true);
            handler.postDelayed(replayTask, REPLAY_FRAME_MS);
        }
    }

    /** Place la flèche sur le point n° index de la plage affichée. */
    private void showReplayAt(int index, boolean moveSeek) {
        if (rangeSize() == 0) {
            return;
        }
        Position p = dayPoints.get(rangeFrom + Math.max(0, Math.min(index, rangeSize() - 1)));
        GeoPoint point = geo(p);
        replayMarker.setPosition(point);
        // osmdroid tourne dans le sens inverse des aiguilles d'une montre : cap négatif
        replayMarker.setRotation((float) -p.course);
        replayMarker.setVisible(true);
        if (moveSeek) {
            replaySeek.setProgress(index);
        }
        replayText.setText(getString(R.string.replay_position, time(p.timestamp), speedText(p.speedKmh)));
        // Suivre la flèche si elle sort de l'écran
        if (!map.getBoundingBox().contains(point)) {
            map.getController().animateTo(point);
        }
        map.invalidate();
    }

    private void hideReplay() {
        replayMarker.setVisible(false);
    }

    // ------------------------------------------------------------------ Maintenant + Boîtier

    private void loadStatus() {
        statusCall = ApiClient.vehicles(this).status(vehicleId);
        statusCall.enqueue(new Callback<VehicleStatus>() {
            @Override
            public void onResponse(@NonNull Call<VehicleStatus> call,
                                   @NonNull Response<VehicleStatus> response) {
                VehicleStatus status = response.body();
                if (response.isSuccessful() && status != null) {
                    showStatus(status);
                } else {
                    handleError(response.code());
                }
            }

            @Override
            public void onFailure(@NonNull Call<VehicleStatus> call, @NonNull Throwable t) {
                if (!call.isCanceled()) {
                    networkError();
                }
            }
        });
    }

    private void showStatus(VehicleStatus s) {
        GeoPoint point = new GeoPoint(s.latitude, s.longitude);
        liveMarker.setPosition(point);
        liveMarker.setSnippet(speedText(s.speedKmh));
        appendLivePoint(s);

        // Sans historique (début de journée), on centre sur la position
        if (firstPosition && !historyZoomed) {
            map.getController().setCenter(point);
        }
        firstPosition = false;

        // Ligne 1 : en mouvement / à l'arrêt depuis...
        String state;
        if (s.moving) {
            state = getString(R.string.status_moving, speedText(s.speedKmh));
        } else if (s.stoppedMoreThan24h) {
            state = getString(R.string.stopped_over_24h);
        } else if (s.stoppedSince != null) {
            long minutes = PositionFormatter.minutesAgo(s.stoppedSince, OffsetDateTime.now());
            state = getString(R.string.status_stopped_for, duration((int) Math.max(0, minutes)));
        } else {
            state = getString(R.string.status_stopped);
        }
        if (s.simulated) {
            state += " · " + getString(R.string.simulated);
        }
        statusText.setText(state);

        // Ligne 2 : adresse
        addressText.setText(address(s.address));

        // Ligne 3 : contact · vitesse · heure de la dernière position
        StringBuilder details = new StringBuilder();
        if (s.ignition != null) {
            details.append(getString(s.ignition ? R.string.ignition_on : R.string.ignition_off)).append(" · ");
        }
        details.append(speedText(s.speedKmh)).append('\n');
        details.append(getString(R.string.last_update, time(s.timestamp), ago(s.timestamp)));
        detailText.setText(details.toString());

        showDevice(s.device);
        map.invalidate();
    }

    /** Ajoute la position actuelle à la journée (le trajet "grandit" en direct). */
    private void appendLivePoint(VehicleStatus s) {
        if (s.timestamp == null
                || !today().equals(TripTimeline.localDate(s.timestamp, ZoneId.systemDefault()))) {
            return; // position d'un autre jour
        }
        String last = dayTimes.isEmpty() ? null : dayTimes.get(dayTimes.size() - 1);
        if (last != null && !TripTimeline.isAfter(s.timestamp, last)) {
            return; // déjà connue
        }
        Position p = new Position();
        p.timestamp = s.timestamp;
        p.latitude = s.latitude;
        p.longitude = s.longitude;
        p.speedKmh = s.speedKmh;
        p.course = s.course;
        p.moving = s.moving;
        dayPoints.add(p);
        dayTimes.add(s.timestamp);
        // Journée entière affichée et pas en relecture : on prolonge la ligne
        if (selectedTrip < 0 && rangeTo == dayPoints.size() - 2) {
            rangeTo = dayPoints.size() - 1;
            track.addPoint(geo(p));
            replaySeek.setMax(Math.max(0, rangeSize() - 1));
        }
    }

    /** Panneau "Boîtier" : chaque valeur absente = "Non fourni par le boîtier". */
    private void showDevice(VehicleStatus.DeviceInfo d) {
        deviceRows.removeAllViews();
        String none = getString(R.string.device_not_provided);
        if (d == null) {
            d = new VehicleStatus.DeviceInfo();
        }
        addDeviceRow(R.string.device_state, d.online == null ? none
                : getString(d.online ? R.string.device_online : R.string.device_offline));
        addDeviceRow(R.string.device_last_comm, d.lastCommunication == null ? none
                : time(d.lastCommunication) + " (" + ago(d.lastCommunication) + ")");
        addDeviceRow(R.string.device_power, d.externalVoltage == null ? none
                : TripTimeline.volts(d.externalVoltage));
        String battery;
        if (d.batteryVoltage != null && d.batteryLevel != null) {
            battery = getString(R.string.device_battery_value, TripTimeline.volts(d.batteryVoltage), d.batteryLevel);
        } else if (d.batteryVoltage != null) {
            battery = TripTimeline.volts(d.batteryVoltage);
        } else if (d.batteryLevel != null) {
            battery = getString(R.string.device_battery_percent, d.batteryLevel);
        } else {
            battery = none;
        }
        addDeviceRow(R.string.device_battery, battery);
        addDeviceRow(R.string.device_gps, d.satellites == null ? none
                : getResources().getQuantityString(R.plurals.satellites, d.satellites, d.satellites));
        addDeviceRow(R.string.device_gsm, d.gsmSignal == null ? none
                : getString(R.string.device_gsm_value, TripTimeline.bars(d.gsmSignal), d.gsmSignal));
    }

    private void addDeviceRow(int labelRes, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int pad = Math.round(4 * getResources().getDisplayMetrics().density);
        row.setPadding(0, pad, 0, pad);

        TextView label = new TextView(this);
        label.setText(labelRes);
        label.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        label.setTextSize(13);
        row.addView(label, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView text = new TextView(this);
        text.setText(value);
        text.setTextColor(Color.parseColor("#1F2933"));
        text.setTextSize(13);
        text.setGravity(Gravity.END);
        row.addView(text, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f));

        deviceRows.addView(row);
    }

    // ------------------------------------------------------------------ formats

    private String speedText(double speedKmh) {
        return getString(R.string.speed_kmh, PositionFormatter.speedRounded(speedKmh));
    }

    private String km(double value) {
        return PositionFormatter.oneDecimal(value, currentLocale());
    }

    /** 12 -> "12 min" ; 95 -> "1 h 35". */
    private String duration(int minutes) {
        int m = Math.max(0, minutes);
        if (m < 60) {
            return getString(R.string.duration_minutes, m);
        }
        return getString(R.string.duration_hours, m / 60, m % 60);
    }

    private String time(String iso) {
        return iso == null ? "" : PositionFormatter.time(iso, ZoneId.systemDefault());
    }

    private String address(String value) {
        return value == null || value.isEmpty() ? getString(R.string.address_unknown) : value;
    }

    /** "à l'instant", "il y a 5 min", "منذ دقيقتين"... (pluriels gérés par Android). */
    private String ago(String iso) {
        long minutes = PositionFormatter.minutesAgo(iso, OffsetDateTime.now());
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

    private static String today() {
        return LocalDate.now().toString(); // format YYYY-MM-DD
    }

    private static GeoPoint geo(Position p) {
        return new GeoPoint(p.latitude, p.longitude);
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

    // ------------------------------------------------------------------ erreurs + cycle de vie

    private void networkError() {
        statusText.setText(getString(R.string.error_network, ServerConfig.getBaseUrl(this)));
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
        handler.post(refreshTask); // état tout de suite, puis toutes les 30 s
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refreshTask);
        setPlaying(false);
        map.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (historyCall != null) {
            historyCall.cancel();
        }
        if (tripsCall != null) {
            tripsCall.cancel();
        }
        if (statusCall != null) {
            statusCall.cancel();
        }
        super.onDestroy();
    }
}
