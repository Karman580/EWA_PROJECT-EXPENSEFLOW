package com.expenseflow.clone.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/** Simple bar chart; the tallest bar is gold, a tapped bar shows its value. */
public class BarChartView extends View {
    private String[] labels = new String[0];
    private double[] values = new double[0];
    private int sel = -1;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d = getResources().getDisplayMetrics().density;

    public BarChartView(Context c, AttributeSet a) { super(c, a); }

    public void set(String[] labels, double[] values) { this.labels = labels; this.values = values; sel = -1; invalidate(); }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), (int) (190 * d));
    }

    @Override protected void onDraw(Canvas cv) {
        int n = values.length;
        if (n == 0) return;
        double max = 0; int peak = -1;
        for (int i = 0; i < n; i++) if (values[i] > max) { max = values[i]; peak = i; }
        float top = 26 * d, bottom = getHeight() - 22 * d, slot = getWidth() / (float) n, bw = slot * 0.5f;
        p.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < n; i++) {
            float cx = slot * i + slot / 2;
            float h = max <= 0 ? 4 * d : Math.max(4 * d, (float) (values[i] / max) * (bottom - top));
            p.setColor(i == peak ? 0xFFF2C73D : (i == sel ? 0xFF22A866 : 0xFF0F7A4A));
            if (max <= 0) p.setColor(0xFFD5E8DC);
            cv.drawRoundRect(new RectF(cx - bw / 2, bottom - h, cx + bw / 2, bottom), 6 * d, 6 * d, p);
            p.setColor(0xFF6B736D); p.setTextSize(11 * d);
            cv.drawText(labels[i], cx, getHeight() - 5 * d, p);
            if (i == sel || (sel < 0 && i == peak && values[i] > 0)) {
                p.setColor(0xFF201E1D); p.setTextSize(11 * d); p.setFakeBoldText(true);
                cv.drawText(compact(values[i]), cx, bottom - h - 5 * d, p);
                p.setFakeBoldText(false);
            }
        }
    }

    static String compact(double v) {
        if (v >= 100000) return String.format(java.util.Locale.US, "%.1fL", v / 100000);
        if (v >= 1000) return String.format(java.util.Locale.US, "%.1fk", v / 1000);
        return String.format(java.util.Locale.US, "%.0f", v);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN && values.length > 0) {
            sel = Math.min(values.length - 1, Math.max(0, (int) (e.getX() / (getWidth() / (float) values.length))));
            invalidate(); return true;
        }
        return super.onTouchEvent(e);
    }
}
