package com.gpstracker.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.gpstracker.app.R;
import com.gpstracker.app.util.StatsMath;

/**
 * Graphique de la vitesse sur la journée (0 h → 24 h), dessiné sans bibliothèque.
 * - courbe bleue ; morceaux au-dessus de la limite en rouge
 * - limite en pointillés rouges
 * - toucher le graphique = valeur à cette heure (via OnPointListener)
 */
public class SpeedChartView extends View {

    public interface OnPointListener {
        void onPoint(int index);
    }

    /** Au-delà de 10 min sans point, on ne relie pas (trou dans les données). */
    private static final float MAX_GAP_MINUTES = 10f;

    private float[] minutes = new float[0];
    private float[] speeds = new float[0];
    private Integer limit;
    private int selected = -1;
    private OnPointListener listener;

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint over = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint limitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint();
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cursor = new Paint(Paint.ANTI_ALIAS_FLAG);

    public SpeedChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        float d = getResources().getDisplayMetrics().density;
        line.setColor(ContextCompat.getColor(context, R.color.primary));
        line.setStrokeWidth(2f * d);
        line.setStyle(Paint.Style.STROKE);
        over.set(line);
        over.setColor(Color.parseColor("#C62828"));
        over.setStrokeWidth(3f * d);
        limitPaint.setColor(Color.parseColor("#C62828"));
        limitPaint.setStrokeWidth(1.5f * d);
        limitPaint.setStyle(Paint.Style.STROKE);
        limitPaint.setPathEffect(new DashPathEffect(new float[]{8 * d, 6 * d}, 0));
        grid.setColor(Color.parseColor("#E3E8EE"));
        grid.setStrokeWidth(1f * d);
        label.setColor(ContextCompat.getColor(context, R.color.text_secondary));
        label.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11,
                getResources().getDisplayMetrics()));
        cursor.setColor(Color.parseColor("#FF8F00"));
        cursor.setStrokeWidth(1.5f * d);
        setContentDescription(context.getString(R.string.speed_chart_description));
    }

    /** minutesOfDay : 0..1440 ; speeds en km/h (même taille) ; limit null = pas de limite. */
    public void setData(float[] minutesOfDay, float[] speedsKmh, Integer limitKmh) {
        minutes = minutesOfDay;
        speeds = speedsKmh;
        limit = limitKmh;
        selected = -1;
        invalidate();
    }

    public void setOnPointListener(OnPointListener l) {
        listener = l;
    }

    private float left() {
        return 34 * getResources().getDisplayMetrics().density;
    }

    private float bottom() {
        return getHeight() - 18 * getResources().getDisplayMetrics().density;
    }

    private float top() {
        return 8 * getResources().getDisplayMetrics().density;
    }

    private float x(float minute) {
        float w = getWidth() - left() - 8 * getResources().getDisplayMetrics().density;
        return left() + w * minute / 1440f;
    }

    private int yMax() {
        float max = limit == null ? 0 : limit;
        for (float s : speeds) {
            max = Math.max(max, s);
        }
        return StatsMath.niceMax(max);
    }

    private float y(float speed, int yMax) {
        return bottom() - (bottom() - top()) * Math.min(speed, yMax) / yMax;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int yMax = yMax();
        // Grille + vitesses (4 lignes)
        for (int i = 0; i <= 4; i++) {
            int value = yMax * i / 4;
            float yy = y(value, yMax);
            canvas.drawLine(left(), yy, getWidth(), yy, grid);
            canvas.drawText(String.valueOf(value), 2, yy + label.getTextSize() / 3, label);
        }
        // Heures
        for (int h = 0; h <= 24; h += 6) {
            float xx = x(h * 60);
            canvas.drawLine(xx, top(), xx, bottom(), grid);
            String text = h + "h";
            float tw = label.measureText(text);
            canvas.drawText(text, Math.min(Math.max(xx - tw / 2, left()), getWidth() - tw), getHeight() - 2, label);
        }
        // Limite
        if (limit != null) {
            float ly = y(limit, yMax);
            canvas.drawLine(left(), ly, getWidth(), ly, limitPaint);
        }
        // Courbe (rouge au-dessus de la limite)
        for (int i = 1; i < speeds.length; i++) {
            if (minutes[i] - minutes[i - 1] > MAX_GAP_MINUTES) {
                continue;
            }
            boolean above = limit != null && (speeds[i] > limit || speeds[i - 1] > limit);
            canvas.drawLine(x(minutes[i - 1]), y(speeds[i - 1], yMax), x(minutes[i]), y(speeds[i], yMax),
                    above ? over : line);
        }
        // Point touché
        if (selected >= 0 && selected < speeds.length) {
            float sx = x(minutes[selected]);
            canvas.drawLine(sx, top(), sx, bottom(), cursor);
            canvas.drawCircle(sx, y(speeds[selected], yMax), 4 * getResources().getDisplayMetrics().density, cursor);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (speeds.length == 0) {
            return false;
        }
        if (event.getAction() == MotionEvent.ACTION_DOWN || event.getAction() == MotionEvent.ACTION_MOVE) {
            getParent().requestDisallowInterceptTouchEvent(true); // ne pas faire défiler la page
            float w = getWidth() - left() - 8 * getResources().getDisplayMetrics().density;
            float minute = (event.getX() - left()) / w * 1440f;
            int best = 0;
            for (int i = 1; i < minutes.length; i++) {
                if (Math.abs(minutes[i] - minute) < Math.abs(minutes[best] - minute)) {
                    best = i;
                }
            }
            selected = best;
            invalidate();
            if (listener != null) {
                listener.onPoint(best);
            }
            return true;
        }
        return super.onTouchEvent(event);
    }
}
