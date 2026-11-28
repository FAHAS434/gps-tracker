package com.gpstracker.app.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.gpstracker.app.R;
import com.gpstracker.app.api.model.DayTrips;

import java.util.ArrayList;
import java.util.List;

/** Liste des trajets du jour. Un clic = le trajet s'affiche seul sur la carte. */
public class TripAdapter extends RecyclerView.Adapter<TripAdapter.Holder> {

    /** Textes déjà formatés par l'écran (heures, adresses, durée, km). */
    public interface Formatter {
        String times(DayTrips.Trip trip);

        String from(DayTrips.Trip trip);

        String to(DayTrips.Trip trip);

        String details(DayTrips.Trip trip);
    }

    public interface OnTripClick {
        void onTripClick(int index);
    }

    private final Formatter formatter;
    private final OnTripClick listener;
    private final List<DayTrips.Trip> trips = new ArrayList<>();
    private int selected = -1;

    public TripAdapter(Formatter formatter, OnTripClick listener) {
        this.formatter = formatter;
        this.listener = listener;
    }

    public void setTrips(List<DayTrips.Trip> items) {
        trips.clear();
        if (items != null) {
            trips.addAll(items);
        }
        if (selected >= trips.size()) {
            selected = -1;
        }
        notifyDataSetChanged();
    }

    public DayTrips.Trip get(int index) {
        return trips.get(index);
    }

    /** -1 = aucun trajet sélectionné (toute la journée). */
    public void setSelected(int index) {
        selected = index;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_trip, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        DayTrips.Trip trip = trips.get(position);
        h.times.setText(formatter.times(trip));
        h.from.setText("● " + formatter.from(trip));
        h.to.setText("◆ " + formatter.to(trip));
        h.details.setText(formatter.details(trip));
        h.itemView.setBackgroundResource(position == selected
                ? R.drawable.bg_trip_selected : R.drawable.bg_tile);
        h.itemView.setOnClickListener(v -> {
            int pos = h.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                listener.onTripClick(pos);
            }
        });
    }

    @Override
    public int getItemCount() {
        return trips.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView times;
        final TextView from;
        final TextView to;
        final TextView details;

        Holder(View v) {
            super(v);
            times = v.findViewById(R.id.tripTimes);
            from = v.findViewById(R.id.tripFrom);
            to = v.findViewById(R.id.tripTo);
            details = v.findViewById(R.id.tripDetails);
        }
    }
}
