package com.gpstracker.app.ui.admin;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.gpstracker.app.R;

import java.util.ArrayList;
import java.util.List;

/** Liste générique des écrans admin : titre, sous-titre, détail, 0 à 2 boutons. */
public class AdminRowAdapter extends RecyclerView.Adapter<AdminRowAdapter.Holder> {

    public static class Row {
        public String title;
        public String subtitle;
        public String detail;
        public int color;                 // pastille de couleur (0 = aucune)
        public Runnable onClick;
        public String primaryLabel;
        public Runnable onPrimary;
        public String secondaryLabel;
        public Runnable onSecondary;
    }

    private final List<Row> rows = new ArrayList<>();

    public void setRows(List<Row> newRows) {
        rows.clear();
        rows.addAll(newRows);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_admin_row, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Row row = rows.get(position);
        h.title.setText(row.title);
        bind(h.subtitle, row.subtitle);
        bind(h.detail, row.detail);
        h.color.setVisibility(row.color == 0 ? View.GONE : View.VISIBLE);
        h.color.setBackgroundColor(row.color);
        h.itemView.setOnClickListener(row.onClick == null ? null : v -> row.onClick.run());
        h.itemView.setClickable(row.onClick != null);
        bindButton(h.primary, row.primaryLabel, row.onPrimary);
        bindButton(h.secondary, row.secondaryLabel, row.onSecondary);
        h.buttons.setVisibility(row.primaryLabel == null && row.secondaryLabel == null ? View.GONE : View.VISIBLE);
    }

    private static void bind(TextView view, String text) {
        view.setText(text);
        view.setVisibility(text == null || text.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private static void bindButton(Button button, String label, Runnable action) {
        button.setVisibility(label == null ? View.GONE : View.VISIBLE);
        button.setText(label);
        button.setOnClickListener(action == null ? null : v -> action.run());
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView subtitle;
        final TextView detail;
        final View color;
        final View buttons;
        final Button primary;
        final Button secondary;

        Holder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.rowTitle);
            subtitle = itemView.findViewById(R.id.rowSubtitle);
            detail = itemView.findViewById(R.id.rowDetail);
            color = itemView.findViewById(R.id.rowColor);
            buttons = itemView.findViewById(R.id.rowButtons);
            primary = itemView.findViewById(R.id.rowPrimary);
            secondary = itemView.findViewById(R.id.rowSecondary);
        }
    }
}
