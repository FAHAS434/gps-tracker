package com.gpstracker.app.ui;

import android.content.DialogInterface;
import android.graphics.Color;
import android.widget.Button;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.ApiErrors;
import com.gpstracker.app.api.model.EngineCommand;
import com.gpstracker.app.api.model.EngineStatus;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Bouton "Couper le moteur" / "Rétablir le moteur" de la carte.
 * La coupure demande une DOUBLE confirmation. Le serveur refuse si le véhicule roule.
 */
public class EngineController {

    private static final int DANGER = Color.parseColor("#C62828");

    private final AppCompatActivity activity;
    private final int vehicleId;
    private final String vehicleLabel;
    private final Button button;
    private boolean engineStopped;
    private boolean busy;

    public EngineController(AppCompatActivity activity, int vehicleId, String name, String plate, Button button) {
        this.activity = activity;
        this.vehicleId = vehicleId;
        this.vehicleLabel = plate == null ? name : name + " (" + plate + ")";
        this.button = button;
        button.setOnClickListener(v -> onClick());
        updateButton();
    }

    /** Lit l'état actuel (dernière commande réussie). */
    public void load() {
        ApiClient.vehicles(activity).engineStatus(vehicleId).enqueue(new Callback<EngineStatus>() {
            @Override
            public void onResponse(@NonNull Call<EngineStatus> call, @NonNull Response<EngineStatus> response) {
                if (response.isSuccessful() && response.body() != null) {
                    engineStopped = response.body().engineStopped;
                    updateButton();
                }
            }

            @Override
            public void onFailure(@NonNull Call<EngineStatus> call, @NonNull Throwable t) {
                // bouton laissé dans son état par défaut
            }
        });
    }

    private void updateButton() {
        button.setText(engineStopped ? R.string.engine_resume : R.string.engine_stop);
        button.setTextColor(engineStopped ? Color.parseColor("#2E7D32") : DANGER);
        button.setEnabled(!busy);
    }

    private void onClick() {
        if (engineStopped) {
            confirmResume();
        } else {
            confirmStopFirst();
        }
    }

    // ---------- Coupure : double confirmation ----------

    /** Depuis l'alerte du Mode Garde : demande la coupure (double confirmation, refusée > 5 km/h). */
    public void requestStop() {
        if (!busy) {
            confirmStopFirst();
        }
    }

    private void confirmStopFirst() {
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.engine_stop_title)
                .setMessage(activity.getString(R.string.engine_stop_message, vehicleLabel))
                .setPositiveButton(R.string.engine_continue, (d, w) -> confirmStopSecond())
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void confirmStopSecond() {
        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.engine_stop_final_title)
                .setMessage(activity.getString(R.string.engine_stop_final_message, vehicleLabel))
                .setPositiveButton(R.string.engine_stop_confirm, (d, w) -> send(true))
                .setNegativeButton(R.string.action_cancel, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(DialogInterface.BUTTON_POSITIVE).setTextColor(DANGER));
        dialog.show();
    }

    private void confirmResume() {
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.engine_resume_title)
                .setMessage(activity.getString(R.string.engine_resume_message, vehicleLabel))
                .setPositiveButton(R.string.engine_resume, (d, w) -> send(false))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void send(boolean stop) {
        busy = true;
        updateButton();
        Call<EngineCommand> call = stop
                ? ApiClient.vehicles(activity).engineStop(vehicleId)
                : ApiClient.vehicles(activity).engineResume(vehicleId);
        call.enqueue(new Callback<EngineCommand>() {
            @Override
            public void onResponse(@NonNull Call<EngineCommand> call, @NonNull Response<EngineCommand> response) {
                busy = false;
                EngineCommand result = response.body();
                if (response.isSuccessful() && result != null) {
                    engineStopped = stop;
                    boolean simulated = "simulated".equals(result.status);
                    int message = stop
                            ? (simulated ? R.string.engine_stop_simulated : R.string.engine_stop_sent)
                            : (simulated ? R.string.engine_resume_simulated : R.string.engine_resume_sent);
                    toast(activity.getString(message));
                } else {
                    // 409 : véhicule en mouvement / vitesse inconnue ; 502 : traceur injoignable
                    String detail = ApiErrors.detail(response);
                    toast(detail != null ? detail : activity.getString(R.string.error_server, response.code()));
                }
                updateButton();
            }

            @Override
            public void onFailure(@NonNull Call<EngineCommand> call, @NonNull Throwable t) {
                busy = false;
                updateButton();
                toast(activity.getString(R.string.error_network_short));
            }
        });
    }

    private void toast(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }
}
