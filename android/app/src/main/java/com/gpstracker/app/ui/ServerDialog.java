package com.gpstracker.app.ui;

import android.app.Activity;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.auth.TokenManager;
import com.gpstracker.app.config.ApiConfig;
import com.gpstracker.app.config.ServerConfig;
import com.gpstracker.app.util.ServerUrl;

/**
 * Fenêtre (cachée) pour changer l'adresse du serveur sans recompiler l'app.
 * Ouverte par un appui long sur le titre de l'écran de connexion.
 */
public final class ServerDialog {

    private ServerDialog() {
    }

    public static void show(Activity activity) {
        EditText input = new EditText(activity);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setTextDirection(View.TEXT_DIRECTION_LTR); // une URL s'écrit de gauche à droite, même en arabe
        input.setSingleLine(true);
        input.setHint(R.string.server_hint);
        input.setText(ServerConfig.getBaseUrl(activity));
        input.setSelection(input.getText().length());

        int padding = (int) (20 * activity.getResources().getDisplayMetrics().density);
        FrameLayout container = new FrameLayout(activity);
        container.setPadding(padding, padding / 2, padding, 0);
        container.addView(input);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.server_title)
                .setMessage(activity.getString(R.string.server_default, ApiConfig.BASE_URL))
                .setView(container)
                .setPositiveButton(R.string.server_save, null) // remplacé ci-dessous (pour ne pas fermer si invalide)
                .setNegativeButton(R.string.server_cancel, null)
                .setNeutralButton(R.string.server_reset, (d, which) -> {
                    ServerConfig.reset(activity);
                    applyChange(activity);
                })
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String url = ServerUrl.normalize(input.getText().toString());
            if (url == null) {
                input.setError(activity.getString(R.string.server_invalid));
                return;
            }
            if (!url.equals(ServerConfig.getBaseUrl(activity))) {
                ServerConfig.setBaseUrl(activity, url);
                applyChange(activity);
            }
            dialog.dismiss();
        }));
        dialog.show();
    }

    /** Nouveau serveur : le client HTTP est recréé et l'ancien token n'est plus valable. */
    private static void applyChange(Activity activity) {
        ApiClient.reset();
        new TokenManager(activity).clear();
        Toast.makeText(activity,
                activity.getString(R.string.server_changed, ServerConfig.getBaseUrl(activity)),
                Toast.LENGTH_LONG).show();
    }
}
