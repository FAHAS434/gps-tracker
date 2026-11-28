package com.gpstracker.app.push;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.TaskStackBuilder;
import androidx.core.content.ContextCompat;

import com.gpstracker.app.R;
import com.gpstracker.app.config.ApiConfig;
import com.gpstracker.app.ui.MapActivity;
import com.gpstracker.app.util.PhoneNumbers;

import java.util.Map;

/**
 * Notification "Votre véhicule a démarré !" avec 3 boutons :
 * voir sur la carte / couper le moteur (double confirmation dans l'app, refusé > 5 km/h) /
 * appeler l'atelier.
 */
public final class GuardNotifier {

    public static final String CHANNEL_ID = "guard_alerts";

    private GuardNotifier() {
    }

    public static void createChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    context.getString(R.string.guard_channel_name), NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription(context.getString(R.string.guard_channel_description));
            channel.enableVibration(true);
            channel.enableLights(true);
            channel.setLightColor(Color.RED);
            context.getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
    }

    static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException | NullPointerException e) {
            return fallback;
        }
    }

    public static void show(Context context, Map<String, String> data) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return; // l'utilisateur a refusé les notifications : l'alerte reste dans l'app
        }
        createChannel(context);
        int vehicleId = parseInt(data.get("vehicle_id"), -1);
        String name = data.get("vehicle_name");
        String plate = data.get("plate");
        String title = context.getString(R.string.guard_alert_title);
        String body = context.getString(R.string.guard_alert_body,
                name == null ? "" : name, plate == null ? "" : plate,
                "ignition".equals(data.get("reason"))
                        ? context.getString(R.string.guard_reason_ignition)
                        : context.getString(R.string.guard_reason_movement));

        NotificationCompat.Builder n = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notifications)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setColor(Color.parseColor("#C62828"))
                .setAutoCancel(true)
                .setContentIntent(mapIntent(context, vehicleId, name, plate, null, 0))
                .addAction(0, context.getString(R.string.guard_action_map),
                        mapIntent(context, vehicleId, name, plate, null, 1))
                .addAction(0, context.getString(R.string.guard_action_engine),
                        mapIntent(context, vehicleId, name, plate, MapActivity.ACTION_ENGINE_STOP, 2))
                .addAction(0, context.getString(R.string.guard_action_workshop), PendingIntent.getActivity(context,
                        vehicleId * 10 + 3,
                        new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + PhoneNumbers.forDial(ApiConfig.WORKSHOP_PHONE))),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        try {
            NotificationManagerCompat.from(context).notify(1000 + Math.max(vehicleId, 0), n.build());
        } catch (SecurityException e) {
            // permission retirée entre-temps
        }
    }

    private static PendingIntent mapIntent(Context context, int vehicleId, String name, String plate, String action,
                                           int requestCode) {
        Intent intent = new Intent(context, MapActivity.class);
        intent.putExtra(MapActivity.EXTRA_VEHICLE_ID, vehicleId);
        intent.putExtra(MapActivity.EXTRA_VEHICLE_NAME, name);
        intent.putExtra(MapActivity.EXTRA_VEHICLE_PLATE, plate);
        intent.putExtra(MapActivity.EXTRA_FROM_GUARD, true);
        if (action != null) {
            intent.putExtra(MapActivity.EXTRA_ACTION, action);
        }
        // Pile d'écrans : retour depuis la carte -> liste des véhicules
        return TaskStackBuilder.create(context)
                .addNextIntentWithParentStack(intent)
                .getPendingIntent(vehicleId * 10 + requestCode,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
