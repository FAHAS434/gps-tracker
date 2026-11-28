package com.gpstracker.app.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.ApiErrors;
import com.gpstracker.app.api.model.ShareLinkResponse;
import com.gpstracker.app.api.model.ShareRequest;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Partage de la position : crée un lien temporaire (page web publique avec carte)
 * et l'envoie sur WhatsApp (ou une autre appli si WhatsApp n'est pas installé).
 */
public class ShareController {

    /** Durées proposées (heures). */
    static final int[] HOURS = {1, 4, 8, 24};
    private static final String[] WHATSAPP_PACKAGES = {"com.whatsapp", "com.whatsapp.w4b"};

    private final AppCompatActivity activity;
    private final int vehicleId;
    private final String vehicleName;

    public ShareController(AppCompatActivity activity, int vehicleId, String vehicleName) {
        this.activity = activity;
        this.vehicleId = vehicleId;
        this.vehicleName = vehicleName;
    }

    /** 1. Choix de la durée de validité du lien. */
    public void start() {
        String[] labels = new String[HOURS.length];
        for (int i = 0; i < HOURS.length; i++) {
            labels[i] = duration(HOURS[i]);
        }
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.share_duration_title)
                .setItems(labels, (d, which) -> createLink(HOURS[which]))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private String duration(int hours) {
        return activity.getResources().getQuantityString(R.plurals.share_hours, hours, hours);
    }

    /** 2. Création du lien sur le serveur. */
    private void createLink(int hours) {
        ApiClient.vehicles(activity).share(vehicleId, new ShareRequest(hours)).enqueue(new Callback<ShareLinkResponse>() {
            @Override
            public void onResponse(@NonNull Call<ShareLinkResponse> call,
                                   @NonNull Response<ShareLinkResponse> response) {
                ShareLinkResponse link = response.body();
                if (response.isSuccessful() && link != null) {
                    send(activity.getString(R.string.share_message, vehicleName, duration(hours), link.url));
                } else {
                    String detail = ApiErrors.detail(response);
                    toast(detail != null ? detail : activity.getString(R.string.error_server, response.code()));
                }
            }

            @Override
            public void onFailure(@NonNull Call<ShareLinkResponse> call, @NonNull Throwable t) {
                toast(activity.getString(R.string.error_network_short));
            }
        });
    }

    /** 3. Envoi : WhatsApp, sinon WhatsApp Business, sinon le menu de partage Android. */
    private void send(String text) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT, text);
        for (String pkg : WHATSAPP_PACKAGES) {
            try {
                intent.setPackage(pkg);
                activity.startActivity(intent);
                return;
            } catch (ActivityNotFoundException e) {
                // appli non installée : on essaie la suivante
            }
        }
        intent.setPackage(null);
        activity.startActivity(Intent.createChooser(intent, activity.getString(R.string.share_menu)));
    }

    private void toast(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }
}
