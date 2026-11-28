package com.gpstracker.app.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.ApiErrors;
import com.gpstracker.app.api.model.GuardStatus;
import com.gpstracker.app.api.model.GuardSwitch;
import com.gpstracker.app.push.PushSetup;
import com.gpstracker.app.util.PositionFormatter;

import java.time.ZoneId;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Bouton "Mode Garde" ON/OFF de l'écran véhicule (anti-vol).
 * - activation : point de garde = position actuelle (refusée si le contact est allumé)
 * - déclenchement (contact allumé ou déplacement > 100 m) : grande alerte dans l'app avec
 *   "Voir sur la carte" / "Couper le moteur" / "Appeler l'atelier" (+ notification push si
 *   configurée, voir push/)
 * - journal des activations et déclenchements, option alarme SMS du boîtier
 */
public class GuardController {

    /** Actions de l'alerte, réalisées par l'écran véhicule. */
    public interface Actions {
        void showOnMap(double latitude, double longitude);

        void stopEngine();
    }

    private static final String PREFS = "guard";

    private final AppCompatActivity activity;
    private final int vehicleId;
    private final MaterialButton button;
    private final Actions actions;
    private GuardStatus status;
    private boolean busy;

    public GuardController(AppCompatActivity activity, int vehicleId, MaterialButton button, Actions actions) {
        this.activity = activity;
        this.vehicleId = vehicleId;
        this.button = button;
        this.actions = actions;
        button.setOnClickListener(v -> onClick());
        update();
    }

    /** Appelé à l'ouverture puis toutes les 30 s (avec l'état du véhicule). */
    public void load() {
        ApiClient.vehicles(activity).guard(vehicleId).enqueue(new Callback<GuardStatus>() {
            @Override
            public void onResponse(@NonNull Call<GuardStatus> call, @NonNull Response<GuardStatus> response) {
                if (response.isSuccessful() && response.body() != null) {
                    show(response.body());
                }
            }

            @Override
            public void onFailure(@NonNull Call<GuardStatus> call, @NonNull Throwable t) {
                // bouton laissé dans son état
            }
        });
    }

    private void show(GuardStatus s) {
        status = s;
        update();
        // Déclenchement pas encore vu sur ce téléphone : grande alerte
        if (s.triggeredAt != null && !s.triggeredAt.equals(prefs().getString(key(), null))) {
            prefs().edit().putString(key(), s.triggeredAt).apply();
            showAlarm(s);
        }
    }

    private String key() {
        return "seen_" + vehicleId;
    }

    private SharedPreferences prefs() {
        return activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private void update() {
        boolean on = status != null && status.enabled;
        boolean triggered = on && status.triggeredAt != null;
        button.setText(triggered ? R.string.guard_button_triggered : on ? R.string.guard_button_on : R.string.guard_button_off);
        int color = triggered ? Color.parseColor("#C62828") : on ? Color.parseColor("#2E7D32")
                : ContextCompat.getColor(activity, R.color.text_secondary);
        button.setTextColor(color);
        button.setStrokeColor(android.content.res.ColorStateList.valueOf(color));
        button.setIconTint(android.content.res.ColorStateList.valueOf(color));
        button.setEnabled(!busy && status != null);
    }

    private void onClick() {
        if (status == null || busy) {
            return;
        }
        if (status.enabled) {
            showOnMenu();
        } else {
            confirmArm();
        }
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private void confirmArm() {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        TextView text = new TextView(activity);
        text.setText(activity.getString(R.string.guard_arm_message, Math.round(status.distanceM)));
        box.addView(text);
        if (!status.pushConfigured || !PushSetup.isAvailable()) {
            TextView warn = new TextView(activity);
            warn.setText(R.string.guard_no_push);
            warn.setTextColor(Color.parseColor("#E65100"));
            warn.setPadding(0, dp(8), 0, 0);
            box.addView(warn);
        }
        CheckBox sms = new CheckBox(activity);
        sms.setText(R.string.guard_sms_option);
        sms.setChecked(status.smsAlarm);
        box.addView(sms);

        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.guard_arm_title)
                .setView(box)
                .setPositiveButton(R.string.guard_arm, (d, w) -> {
                    setGuard(true);
                    if (sms.isChecked() != status.smsAlarm) {
                        setSms(sms.isChecked());
                    }
                })
                .setNeutralButton(R.string.guard_journal, (d, w) -> showJournal())
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void showOnMenu() {
        String[] items = {
                activity.getString(R.string.guard_disarm),
                activity.getString(status.smsAlarm ? R.string.guard_sms_disable : R.string.guard_sms_enable),
                activity.getString(R.string.guard_journal),
        };
        new MaterialAlertDialogBuilder(activity)
                .setTitle(status.triggeredAt != null ? R.string.guard_button_triggered : R.string.guard_button_on)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        setGuard(false);
                    } else if (which == 1) {
                        setSms(!status.smsAlarm);
                    } else {
                        showJournal();
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void setGuard(boolean on) {
        call(ApiClient.vehicles(activity).setGuard(vehicleId, new GuardSwitch(on)),
                on ? R.string.guard_armed : R.string.guard_disarmed);
    }

    private void setSms(boolean on) {
        call(ApiClient.vehicles(activity).setSmsAlarm(vehicleId, new GuardSwitch(on)),
                on ? R.string.guard_sms_enabled : R.string.guard_sms_disabled);
    }

    private void call(Call<GuardStatus> call, int successMessage) {
        busy = true;
        update();
        call.enqueue(new Callback<GuardStatus>() {
            @Override
            public void onResponse(@NonNull Call<GuardStatus> c, @NonNull Response<GuardStatus> response) {
                busy = false;
                if (response.isSuccessful() && response.body() != null) {
                    status = response.body();
                    update();
                    message(activity.getString(successMessage));
                } else {
                    update();
                    String detail = ApiErrors.detail(response);
                    message(detail != null ? detail : activity.getString(R.string.error_server, response.code()));
                }
            }

            @Override
            public void onFailure(@NonNull Call<GuardStatus> c, @NonNull Throwable t) {
                busy = false;
                update();
                message(activity.getString(R.string.error_network_short));
            }
        });
    }

    /** Grande alerte : le véhicule a démarré pendant le Mode Garde. */
    private void showAlarm(GuardStatus s) {
        GuardStatus.Event e = s.lastTrigger();
        String reason = e != null && "movement".equals(e.reason)
                ? activity.getString(R.string.guard_reason_movement)
                : activity.getString(R.string.guard_reason_ignition);
        String when = PositionFormatter.time(s.triggeredAt, ZoneId.systemDefault());
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.guard_alert_title)
                .setIcon(R.drawable.ic_notifications)
                .setMessage(activity.getString(R.string.guard_alarm_message, reason, when))
                .setPositiveButton(R.string.guard_action_engine, (d, w) -> actions.stopEngine())
                .setNeutralButton(R.string.guard_action_workshop, (d, w) -> WorkshopContact.call(activity))
                .setNegativeButton(R.string.guard_action_map, (d, w) -> {
                    if (e != null && e.latitude != null && e.longitude != null) {
                        actions.showOnMap(e.latitude, e.longitude);
                    }
                })
                .show();
    }

    private void showJournal() {
        StringBuilder sb = new StringBuilder();
        if (status.events == null || status.events.isEmpty()) {
            sb.append(activity.getString(R.string.guard_journal_empty));
        } else {
            for (GuardStatus.Event e : status.events) {
                if (sb.length() > 0) {
                    sb.append("\n\n");
                }
                sb.append(PositionFormatter.dateTime(e.createdAt, ZoneId.systemDefault())).append(" · ")
                        .append(kind(e));
                if (e.detail != null) {
                    sb.append('\n').append(e.detail);
                }
            }
        }
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.guard_journal_title)
                .setMessage(sb.toString())
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private String kind(GuardStatus.Event e) {
        switch (e.kind == null ? "" : e.kind) {
            case "armed":
                return activity.getString(R.string.guard_event_armed);
            case "disarmed":
                return activity.getString(R.string.guard_event_disarmed);
            case "triggered":
                return activity.getString(R.string.guard_event_triggered, "movement".equals(e.reason)
                        ? activity.getString(R.string.guard_reason_movement)
                        : activity.getString(R.string.guard_reason_ignition));
            case "sms_on":
                return activity.getString(R.string.guard_sms_enabled);
            case "sms_off":
                return activity.getString(R.string.guard_sms_disabled);
            default:
                return e.kind;
        }
    }

    private void message(String text) {
        new MaterialAlertDialogBuilder(activity)
                .setMessage(text)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }
}
