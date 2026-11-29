package com.hernandez.carlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

/** Tacómetro de arco para la tarjeta OBD. */
public class GaugeView extends View {

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint progress = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint redline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint unitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arc = new RectF();

    private double value = 0;
    private double max = 7000;
    private String unit = "RPM";
    private String label = "MOTOR";
    private int accent = Ui.ACCENT;

    public GaugeView(Context context) {
        super(context);
        init();
    }

    public GaugeView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeCap(Paint.Cap.ROUND);
        track.setColor(0x22FFFFFF);
        progress.setStyle(Paint.Style.STROKE);
        progress.setStrokeCap(Paint.Cap.ROUND);
        progress.setColor(accent);
        redline.setStyle(Paint.Style.STROKE);
        redline.setStrokeCap(Paint.Cap.BUTT);
        redline.setColor(0x66F87171);
        tick.setStyle(Paint.Style.STROKE);
        tick.setStrokeCap(Paint.Cap.ROUND);
        tick.setColor(0x44FFFFFF);
        valuePaint.setColor(Ui.TEXT);
        valuePaint.setTextAlign(Paint.Align.CENTER);
        valuePaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        unitPaint.setColor(Ui.DIM);
        unitPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setColor(Ui.MUTED);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    public void setValue(double v) {
        double clamped = Math.max(0, Math.min(max, v));
        if (Math.abs(clamped - value) < 1) return;
        value = clamped;
        invalidate();
    }

    public void setMax(double max) {
        this.max = Math.max(1, max);
        invalidate();
    }

    public void setAccent(int color) {
        this.accent = color;
        progress.setColor(color);
        invalidate();
    }

    public void setLabels(String unit, String label) {
        this.unit = unit;
        this.label = label;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float dp = getResources().getDisplayMetrics().density;
        float w = getWidth();
        float h = getHeight();
        float size = Math.min(w, h);
        float stroke = 9f * dp;
        float pad = stroke * 1.4f;
        arc.set((w - size) / 2f + pad, (h - size) / 2f + pad,
                (w + size) / 2f - pad, (h + size) / 2f - pad);
        track.setStrokeWidth(stroke);
        progress.setStrokeWidth(stroke);
        redline.setStrokeWidth(stroke);

        canvas.drawArc(arc, 135f, 270f, false, track);
        canvas.drawArc(arc, 135f + 270f * 0.78f, 270f * 0.22f, false, redline);
        float fraction = (float) Math.max(0, Math.min(1, value / max));
        if (fraction > 0.001f) {
            canvas.drawArc(arc, 135f, 270f * fraction, false, progress);
        }

        // Marcas
        float tickOuter = size / 2f - pad - stroke * 0.9f;
        float tickInner = tickOuter - 5f * dp;
        tick.setStrokeWidth(1.6f * dp);
        for (int i = 0; i <= 10; i++) {
            double angle = Math.toRadians(135f + 270f * (i / 10f));
            float cx = w / 2f;
            float cy = h / 2f;
            float x1 = (float) (cx + Math.cos(angle) * tickInner);
            float y1 = (float) (cy + Math.sin(angle) * tickInner);
            float x2 = (float) (cx + Math.cos(angle) * tickOuter);
            float y2 = (float) (cy + Math.sin(angle) * tickOuter);
            canvas.drawLine(x1, y1, x2, y2, tick);
        }

        valuePaint.setTextSize(size * 0.155f);
        unitPaint.setTextSize(size * 0.062f);
        labelPaint.setTextSize(size * 0.048f);
        float cx = w / 2f;
        float cy = h / 2f;
        long shown = Math.round(value);
        canvas.drawText(String.valueOf(shown), cx, cy + size * 0.035f, valuePaint);
        canvas.drawText(unit, cx, cy + size * 0.105f, unitPaint);
        canvas.drawText(label, cx, cy + size * 0.185f, labelPaint);
    }
}
