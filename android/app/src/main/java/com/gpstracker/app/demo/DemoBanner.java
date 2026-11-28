package com.gpstracker.app.demo;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.gpstracker.app.R;

/** Bandeau orange "MODE DÉMO" ajouté sous la barre de titre des écrans. */
public final class DemoBanner {

    private DemoBanner() {
    }

    public static void attach(Activity activity) {
        if (!DemoMode.isEnabled(activity)) {
            return;
        }
        ViewGroup content = activity.findViewById(android.R.id.content);
        View root = content.getChildCount() > 0 ? content.getChildAt(0) : null;
        if (!(root instanceof LinearLayout) || ((LinearLayout) root).getOrientation() != LinearLayout.VERTICAL) {
            return;
        }
        LinearLayout layout = (LinearLayout) root;
        TextView banner = new TextView(activity);
        banner.setText(R.string.demo_banner);
        banner.setBackgroundColor(Color.parseColor("#FFB300"));
        banner.setTextColor(Color.parseColor("#3E2723"));
        banner.setTypeface(Typeface.DEFAULT_BOLD);
        banner.setGravity(Gravity.CENTER);
        int padding = (int) (6 * activity.getResources().getDisplayMetrics().density);
        banner.setPadding(padding, padding, padding, padding);
        // Sous la barre de titre (1er enfant), sinon tout en haut
        layout.addView(banner, Math.min(1, layout.getChildCount()),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }
}
