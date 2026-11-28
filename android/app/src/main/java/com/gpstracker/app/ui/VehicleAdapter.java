package com.gpstracker.app.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.gpstracker.app.R;
import com.gpstracker.app.api.model.Vehicle;

import java.util.ArrayList;
import java.util.List;

/** Affiche la liste des véhicules (une carte par véhicule). */
public class VehicleAdapter extends RecyclerView.Adapter<VehicleAdapter.Holder> {

    public interface OnVehicleClick {
        void onClick(Vehicle vehicle);
    }

    private final List<Vehicle> vehicles = new ArrayList<>();
    private final OnVehicleClick listener;

    public VehicleAdapter(OnVehicleClick listener) {
        this.listener = listener;
    }

    public void setVehicles(List<Vehicle> newVehicles) {
        vehicles.clear();
        if (newVehicles != null) {
            vehicles.addAll(newVehicles);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_vehicle, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Vehicle v = vehicles.get(position);
        holder.name.setText(v.name);
        holder.plate.setText(v.plate);
        holder.imei.setText(holder.itemView.getContext().getString(R.string.imei_label, v.imei));
        holder.itemView.setOnClickListener(view -> listener.onClick(v));
    }

    @Override
    public int getItemCount() {
        return vehicles.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView plate;
        final TextView imei;

        Holder(@NonNull View itemView) {
            super(itemView);
            name = itemView.findViewById(R.id.vehicleName);
            plate = itemView.findViewById(R.id.vehiclePlate);
            imei = itemView.findViewById(R.id.vehicleImei);
        }
    }
}
