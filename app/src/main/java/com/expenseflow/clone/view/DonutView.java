package com.expenseflow.clone.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** Donut chart with a centre caption. */
public class DonutView extends View {
    private double[] values = new double[0];
    private int[] colors = new int[0];
    private String center = "";
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d = getResources().getDisplayMetrics().density;

    public DonutView(Context c, AttributeSet a) { super(c, a); }

    public void set(double[] values, int[] colors, String center) {
        this.values = values; this.colors = colors; this.center = center; invalidate();
    }

    @Override protected void onMeasure(int w, int h) { setMeasuredDimension(MeasureSpec.getSize(w), (int) (190 * d)); }

    @Override protected void onDraw(Canvas cv) {
        float size = Math.min(getWidth(), getHeight()) - 16 * d, stroke = 26 * d;
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        RectF r = new RectF(cx - size / 2 + stroke / 2, cy - size / 2 + stroke / 2, cx + size / 2 - stroke / 2, cy + size / 2 - stroke / 2);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(stroke);
        double total = 0; for (double v : values) total += v;
        if (total <= 0) { p.setColor(0xFFD5E8DC); cv.drawArc(r, 0, 360, false, p); }
        else {
            float a = -90;
            for (int i = 0; i < values.length; i++) {
                float sweep = (float) (values[i] / total * 360);
                p.setColor(colors[i]);
                cv.drawArc(r, a, Math.max(0, sweep - (values.length > 1 ? 1.5f : 0)), false, p);
                a += sweep;
            }
        }
        p.setStyle(Paint.Style.FILL); p.setColor(0xFF201E1D); p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(13 * d); p.setFakeBoldText(true);
        cv.drawText(center, cx, cy + 5 * d, p);
        p.setFakeBoldText(false);
    }
}
