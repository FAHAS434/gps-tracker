package com.gpstracker.app.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.gpstracker.app.R;
import com.gpstracker.app.api.model.AlertItem;
import com.gpstracker.app.util.PositionFormatter;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Liste des alertes : texte traduit selon le type, véhicule, date. */
public class AlertAdapter extends RecyclerView.Adapter<AlertAdapter.Holder> {

    private final List<AlertItem> alerts = new ArrayList<>();

    public void setAlerts(List<AlertItem> newAlerts) {
        alerts.clear();
        if (newAlerts != null) {
            alerts.addAll(newAlerts);
        }
        notifyDataSetChanged();
    }

    /** Texte de l'alerte dans la langue de l'app (sinon le texte du serveur). */
    static String title(Context context, AlertItem a) {
        String type = a.type == null ? "" : a.type;
        switch (type) {
            case "ignition_on":
                return context.getString(R.string.alert_ignition_on);
            case "overspeed":
                long speed = a.speedKmh == null ? 0 : PositionFormatter.speedRounded(a.speedKmh);
                int limit = a.limitKmh == null ? 0 : a.limitKmh;
                return context.getString(R.string.alert_overspeed, speed, limit);
            case "power_cut":
                return context.getString(R.string.alert_power_cut);
            case "geofence_enter":
                return context.getString(R.string.alert_geofence_enter, a.zoneName == null ? "" : a.zoneName);
            case "geofence_exit":
                return context.getString(R.string.alert_geofence_exit, a.zoneName == null ? "" : a.zoneName);
            case "guard":
                return context.getString(R.string.guard_alert_title);
            default:
                return a.message == null ? "" : a.message;
        }
    }

    static int color(String type) {
        if ("overspeed".equals(type) || "power_cut".equals(type) || "guard".equals(type)) {
            return Color.parseColor("#C62828"); // rouge : danger
        }
        if (type != null && type.startsWith("geofence")) {
            return Color.parseColor("#6A1B9A"); // violet : zones
        }
        return Color.parseColor("#1565C0");     // bleu : information
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_alert, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        AlertItem a = alerts.get(position);
        Context context = holder.itemView.getContext();
        holder.title.setText(title(context, a));
        holder.title.setTypeface(null, a.read ? Typeface.NORMAL : Typeface.BOLD);
        holder.detail.setText(a.vehicleName + " · "
                + PositionFormatter.dateTime(a.occurredAt, ZoneId.systemDefault()));
        holder.color.setBackgroundColor(color(a.type));
        holder.newLabel.setVisibility(a.read ? View.GONE : View.VISIBLE);
    }

    @Override
    public int getItemCount() {
        return alerts.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView detail;
        final TextView newLabel;
        final View color;

        Holder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.alertTitle);
            detail = itemView.findViewById(R.id.alertDetail);
            newLabel = itemView.findViewById(R.id.alertNew);
            color = itemView.findViewById(R.id.alertColor);
        }
    }
}
