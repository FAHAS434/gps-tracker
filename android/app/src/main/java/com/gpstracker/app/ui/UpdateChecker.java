package com.gpstracker.app.ui;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.gpstracker.app.BuildConfig;
import com.gpstracker.app.R;
import com.gpstracker.app.api.ApiClient;
import com.gpstracker.app.api.model.AppVersion;
import com.gpstracker.app.demo.DemoMode;
import com.gpstracker.app.util.UpdatePolicy;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Au démarrage : demande au serveur la dernière version (GET /app/version) et
 * propose de la télécharger si elle est plus récente que l'app installée.
 */
public final class UpdateChecker {

    private static final String PREFS = "update";
    private static final String KEY_IGNORED = "ignored_version_code";
    private static boolean checkedThisLaunch;

    private UpdateChecker() {
    }

    /** Une seule vérification par lancement de l'app (et jamais en mode démo). */
    public static void check(Activity activity) {
        if (checkedThisLaunch || DemoMode.isEnabled(activity)) {
            return;
        }
        checkedThisLaunch = true;
        ApiClient.auth(activity).appVersion().enqueue(new Callback<AppVersion>() {
            @Override
            public void onResponse(@NonNull Call<AppVersion> call, @NonNull Response<AppVersion> response) {
                AppVersion latest = response.body();
                if (!response.isSuccessful() || latest == null || activity.isFinishing()) {
                    return;
                }
                if (UpdatePolicy.shouldPropose(BuildConfig.VERSION_CODE, latest.versionCode,
                        latest.downloadUrl, ignoredVersion(activity))) {
                    propose(activity, latest);
                }
            }

            @Override
            public void onFailure(@NonNull Call<AppVersion> call, @NonNull Throwable t) {
                checkedThisLaunch = false; // pas de réseau : on réessaiera au prochain écran
            }
        });
    }

    private static void propose(Activity activity, AppVersion latest) {
        String message = activity.getString(R.string.update_message,
                TextUtils.isEmpty(latest.versionName) ? String.valueOf(latest.versionCode) : latest.versionName,
                BuildConfig.VERSION_NAME);
        if (!TextUtils.isEmpty(latest.releaseNotes)) {
            message += "\n\n" + latest.releaseNotes;
        }
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.update_title)
                .setMessage(message)
                .setPositiveButton(R.string.update_download, (d, w) -> download(activity, latest.downloadUrl))
                .setNegativeButton(R.string.update_later, null)
                .setNeutralButton(R.string.update_ignore, (d, w) -> prefs(activity).edit()
                        .putInt(KEY_IGNORED, latest.versionCode).apply())
                .show();
    }

    /** Ouvre le lien dans le navigateur : il télécharge l'APK, puis Android propose de l'installer. */
    private static void download(Activity activity, String url) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, R.string.workshop_no_app, Toast.LENGTH_LONG).show();
        }
    }

    private static int ignoredVersion(Context context) {
        return prefs(context).getInt(KEY_IGNORED, 0);
    }

    private static android.content.SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
