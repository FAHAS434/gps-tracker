package com.gpstracker.app.ui;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.gpstracker.app.R;
import com.gpstracker.app.config.ApiConfig;
import com.gpstracker.app.util.PhoneNumbers;

/** "Contacter l'atelier" : appel téléphonique ou WhatsApp (numéro dans ApiConfig). */
public final class WorkshopContact {

    private WorkshopContact() {
    }

    public static void show(Activity activity) {
        String[] choices = {
                activity.getString(R.string.workshop_call),
                activity.getString(R.string.workshop_whatsapp),
        };
        new MaterialAlertDialogBuilder(activity)
                .setTitle(activity.getString(R.string.workshop_title) + " · " + ApiConfig.WORKSHOP_PHONE)
                .setItems(choices, (d, which) -> {
                    if (which == 0) {
                        call(activity);
                    } else {
                        whatsapp(activity);
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    /** Ouvre le composeur avec le numéro (aucune permission nécessaire : l'utilisateur appuie sur Appeler). */
    private static void call(Activity activity) {
        Intent intent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + PhoneNumbers.forDial(ApiConfig.WORKSHOP_PHONE)));
        start(activity, intent);
    }

    /** Ouvre la conversation WhatsApp avec un message pré-rempli. */
    private static void whatsapp(Activity activity) {
        openWhatsApp(activity, activity.getString(R.string.workshop_message));
    }

    /** WhatsApp de l'atelier avec le message donné (ex. demande d'ajout de véhicule). */
    public static void openWhatsApp(Activity activity, String message) {
        String url = "https://wa.me/" + PhoneNumbers.forWhatsApp(ApiConfig.WORKSHOP_PHONE)
                + "?text=" + Uri.encode(message);
        start(activity, new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
    }

    private static void start(Activity activity, Intent intent) {
        try {
            activity.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, R.string.workshop_no_app, Toast.LENGTH_LONG).show();
        }
    }
}
