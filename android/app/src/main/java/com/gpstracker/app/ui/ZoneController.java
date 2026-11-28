package com.gpstracker.app.ui;

import android.graphics.Color;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.model.Zone;
import com.gpstracker.app.api.model.ZoneCreateRequest;
import com.gpstracker.app.util.ZoneInput;

import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Polygon;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Zones (géofencing) sur la carte d'un véhicule :
 * - dessin des zones (cercles violets)
 * - création : appui long sur la carte -> nom + rayon
 * - suppression : toucher une zone, ou menu "Zones"
 */
public class ZoneController {

    private static final int ZONE_COLOR = Color.parseColor("#6A1B9A");
    private static final int ZONE_FILL = Color.argb(50, 106, 27, 154);
    private static final String DEFAULT_RADIUS = "500";

    private final AppCompatActivity activity;
    private final MapView map;
    private final int vehicleId;
    private final List<Zone> zones = new ArrayList<>();
    private final List<Polygon> drawn = new ArrayList<>();

    public ZoneController(AppCompatActivity activity, MapView map, int vehicleId) {
        this.activity = activity;
        this.map = map;
        this.vehicleId = vehicleId;
    }

    /** Charge les zones du véhicule et les dessine. */
    public void load() {
        ApiClient.vehicles(activity).zones(vehicleId).enqueue(new Callback<List<Zone>>() {
            @Override
            public void onResponse(@NonNull Call<List<Zone>> call, @NonNull Response<List<Zone>> response) {
                if (response.isSuccessful() && response.body() != null) {
                    zones.clear();
                    zones.addAll(response.body());
                    redraw();
                }
            }

            @Override
            public void onFailure(@NonNull Call<List<Zone>> call, @NonNull Throwable t) {
                // carte utilisable sans les zones ; nouvel essai au prochain affichage
            }
        });
    }

    private void redraw() {
        map.getOverlays().removeAll(drawn);
        drawn.clear();
        for (Zone zone : zones) {
            Polygon circle = new Polygon(map);
            circle.setPoints(Polygon.pointsAsCircle(new GeoPoint(zone.latitude, zone.longitude), zone.radiusM));
            circle.setFillColor(ZONE_FILL);
            circle.getOutlinePaint().setColor(ZONE_COLOR);
            circle.getOutlinePaint().setStrokeWidth(4f);
            circle.setTitle(zone.name);
            circle.setOnClickListener((polygon, mapView, eventPos) -> {
                confirmDelete(zone);
                return true;
            });
            // index 1 : au-dessus de l'écouteur d'appui long (index 0), sous le trajet et le marqueur
            map.getOverlays().add(Math.min(1, map.getOverlays().size()), circle);
            drawn.add(circle);
        }
        map.invalidate();
    }

    /** Appui long sur la carte : formulaire de création centré sur ce point. */
    public void showCreateDialog(GeoPoint center) {
        int padding = (int) (20 * activity.getResources().getDisplayMetrics().density);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(padding, padding / 2, padding, 0);

        EditText nameInput = new EditText(activity);
        nameInput.setHint(R.string.zone_name_hint);
        nameInput.setSingleLine(true);
        nameInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        form.addView(nameInput);

        EditText radiusInput = new EditText(activity);
        radiusInput.setHint(R.string.zone_radius_hint);
        radiusInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        radiusInput.setText(DEFAULT_RADIUS);
        form.addView(radiusInput);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.zone_create_title)
                .setView(form)
                .setPositiveButton(R.string.zone_create, null) // validé ci-dessous (ne ferme pas si invalide)
                .setNegativeButton(R.string.action_cancel, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = ZoneInput.name(nameInput.getText().toString());
            Integer radius = ZoneInput.radius(radiusInput.getText().toString());
            if (name == null) {
                nameInput.setError(activity.getString(R.string.zone_invalid_name));
                return;
            }
            if (radius == null) {
                radiusInput.setError(activity.getString(R.string.zone_invalid_radius));
                return;
            }
            dialog.dismiss();
            create(new ZoneCreateRequest(name, center.getLatitude(), center.getLongitude(), radius));
        }));
        dialog.show();
    }

    private void create(ZoneCreateRequest request) {
        ApiClient.vehicles(activity).createZone(vehicleId, request).enqueue(new Callback<Zone>() {
            @Override
            public void onResponse(@NonNull Call<Zone> call, @NonNull Response<Zone> response) {
                if (response.isSuccessful() && response.body() != null) {
                    zones.add(response.body());
                    redraw();
                    toast(activity.getString(R.string.zone_created, response.body().name));
                } else {
                    toast(activity.getString(R.string.error_server, response.code()));
                }
            }

            @Override
            public void onFailure(@NonNull Call<Zone> call, @NonNull Throwable t) {
                toast(activity.getString(R.string.error_network_short));
            }
        });
    }

    /** Menu "Zones" : liste ; toucher une zone propose de la supprimer. */
    public void showList() {
        if (zones.isEmpty()) {
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.zones_menu)
                    .setMessage(R.string.zones_none)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            return;
        }
        String[] labels = new String[zones.size()];
        for (int i = 0; i < zones.size(); i++) {
            labels[i] = activity.getString(R.string.zone_item, zones.get(i).name, zones.get(i).radiusM);
        }
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.zones_menu)
                .setItems(labels, (d, which) -> {
                    Zone zone = zones.get(which);
                    map.getController().animateTo(new GeoPoint(zone.latitude, zone.longitude));
                    confirmDelete(zone);
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void confirmDelete(Zone zone) {
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.zone_delete_title)
                .setMessage(activity.getString(R.string.zone_delete_message, zone.name))
                .setPositiveButton(R.string.action_delete, (d, w) -> delete(zone))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void delete(Zone zone) {
        ApiClient.vehicles(activity).deleteZone(zone.id).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(@NonNull Call<Void> call, @NonNull Response<Void> response) {
                if (response.isSuccessful()) {
                    zones.remove(zone);
                    redraw();
                    toast(activity.getString(R.string.zone_deleted));
                } else {
                    toast(activity.getString(R.string.error_server, response.code()));
                }
            }

            @Override
            public void onFailure(@NonNull Call<Void> call, @NonNull Throwable t) {
                toast(activity.getString(R.string.error_network_short));
            }
        });
    }

    private void toast(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }
}
