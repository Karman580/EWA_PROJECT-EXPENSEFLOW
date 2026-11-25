package com.expenseflow.clone.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

/** Line chart with light gridlines and sparse x labels. Handles a single point / all-zero data. */
public class LineChartView extends View {
    private double[] values = new double[0];
    private String[] labels = new String[0];
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d = getResources().getDisplayMetrics().density;

    public LineChartView(Context c, AttributeSet a) { super(c, a); }

    public void set(String[] labels, double[] values) { this.labels = labels; this.values = values; invalidate(); }

    @Override protected void onMeasure(int w, int h) { setMeasuredDimension(MeasureSpec.getSize(w), (int) (190 * d)); }

    @Override protected void onDraw(Canvas cv) {
        int n = values.length;
        float l = 8 * d, r = getWidth() - 8 * d, top = 12 * d, bot = getHeight() - 24 * d;
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1);
        p.setColor(0xFFE1EDE6);
        for (int i = 0; i <= 3; i++) { float y = top + (bot - top) * i / 3f; cv.drawLine(l, y, r, y, p); }
        if (n == 0) return;
        double max = 0; for (double v : values) max = Math.max(max, v);
        if (max <= 0) max = 1;
        Path path = new Path();
        float[] xs = new float[n], ys = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = n == 1 ? (l + r) / 2 : l + (r - l) * i / (n - 1);
            ys[i] = bot - (float) (values[i] / max) * (bot - top);
            if (i == 0) path.moveTo(xs[i], ys[i]); else path.lineTo(xs[i], ys[i]);
        }
        p.setColor(0xFF0F7A4A); p.setStrokeWidth(3 * d); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        cv.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < n; i++) {
            if (i == n - 1) { p.setColor(0xFFF2C73D); cv.drawCircle(xs[i], ys[i], 5 * d, p); }
            else if (n <= 12) { p.setColor(0xFF0F7A4A); cv.drawCircle(xs[i], ys[i], 3 * d, p); }
        }
        p.setColor(0xFF6B736D); p.setTextSize(10 * d); p.setTextAlign(Paint.Align.CENTER);
        int step = Math.max(1, n / 6);
        for (int i = 0; i < n; i += step) cv.drawText(labels[i], xs[i], getHeight() - 6 * d, p);
    }
}
