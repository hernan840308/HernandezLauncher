package com.hernandez.carlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

/** Mapa decorativo con la ruta activa; la información real viene de Waze. */
public class RouteMapView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint road = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint roadLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint block = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint routeGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint route = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint marker = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path routePath = new Path();
    private final PathMeasure measure = new PathMeasure();
    private final RectF rect = new RectF();

    private boolean navActive;
    private float phase;
    private float density = 1f;
    private int accent = Ui.ACCENT;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!navActive || !isAttachedToWindow()) return;
            phase += 0.035f;
            invalidate();
            postDelayed(this, 70L);
        }
    };

    public RouteMapView(Context context) {
        super(context);
        init();
    }

    public RouteMapView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        density = getResources().getDisplayMetrics().density;
        road.setStyle(Paint.Style.STROKE);
        road.setStrokeCap(Paint.Cap.ROUND);
        road.setColor(0xFF1D3442);
        road.setStrokeWidth(15f * density);
        roadLine.setStyle(Paint.Style.STROKE);
        roadLine.setStrokeCap(Paint.Cap.ROUND);
        roadLine.setColor(0x664E7183);
        roadLine.setStrokeWidth(1.3f * density);
        routeGlow.setStyle(Paint.Style.STROKE);
        routeGlow.setStrokeCap(Paint.Cap.ROUND);
        routeGlow.setStrokeJoin(Paint.Join.ROUND);
        routeGlow.setColor(0x5538BDF8);
        routeGlow.setStrokeWidth(18f * density);
        route.setStyle(Paint.Style.STROKE);
        route.setStrokeCap(Paint.Cap.ROUND);
        route.setStrokeJoin(Paint.Join.ROUND);
        route.setColor(accent);
        route.setStrokeWidth(7f * density);
        marker.setStyle(Paint.Style.FILL);
        textPaint.setColor(0x33E2E8F0);
        textPaint.setTextSize(9f * density);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    public void setNavActive(boolean active) {
        if (navActive == active) return;
        navActive = active;
        removeCallbacks(tick);
        if (navActive) post(tick);
        invalidate();
    }

    public void setAccent(int color) {
        accent = color;
        route.setColor(color);
        routeGlow.setColor(Ui.withAlpha(color, 0x55));
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        buildPath(w, h);
    }

    private void buildPath(float w, float h) {
        routePath.reset();
        routePath.moveTo(w * 0.09f, h * 0.92f);
        routePath.cubicTo(w * 0.16f, h * 0.86f, w * 0.21f, h * 0.72f,
                w * 0.32f, h * 0.69f);
        routePath.cubicTo(w * 0.47f, h * 0.65f, w * 0.56f, h * 0.70f,
                w * 0.61f, h * 0.60f);
        routePath.cubicTo(w * 0.66f, h * 0.50f, w * 0.60f, h * 0.39f,
                w * 0.70f, h * 0.33f);
        routePath.cubicTo(w * 0.78f, h * 0.28f, w * 0.81f, h * 0.22f,
                w * 0.91f, h * 0.18f);
        measure.setPath(routePath, false);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        paint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xFF0A1620, 0xFF0C1B26, 0xFF08131B},
                null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        drawBlocks(canvas, w, h);
        drawRoads(canvas, w, h);
        drawRoute(canvas, w, h);
        drawCompass(canvas, w, h);
    }

    private void drawBlocks(Canvas canvas, float w, float h) {
        int cols = 8;
        int rows = 6;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                int seed = row * 31 + col * 17;
                if ((seed % 11) == 0) continue;
                float cw = w / cols;
                float ch = h / rows;
                float left = col * cw + cw * 0.18f;
                float top = row * ch + ch * 0.18f;
                float right = left + cw * (0.48f + (seed % 3) * 0.07f);
                float bottom = top + ch * (0.38f + (seed % 4) * 0.05f);
                int color;
                int pick = seed % 9;
                if (pick == 0) color = 0xFF113025;
                else if (pick == 1) color = 0xFF0D2A38;
                else if (pick == 4) color = 0xFF14252F;
                else color = 0xFF10212C;
                block.setColor(color);
                rect.set(left, top, right, bottom);
                canvas.drawRoundRect(rect, 3f * density, 3f * density, block);
            }
        }
        textPaint.setAlpha(30);
        canvas.drawText("NORTE", w * 0.14f, h * 0.16f, textPaint);
        canvas.drawText("CENTRO", w * 0.55f, h * 0.58f, textPaint);
        canvas.drawText("AV. PRINCIPAL", w * 0.63f, h * 0.86f, textPaint);
    }

    private void drawRoads(Canvas canvas, float w, float h) {
        Path p = new Path();
        p.moveTo(-w * 0.05f, h * 0.22f);
        p.cubicTo(w * 0.25f, h * 0.18f, w * 0.62f, h * 0.28f, w * 1.05f, h * 0.20f);
        canvas.drawPath(p, road);
        canvas.drawPath(p, roadLine);

        p.reset();
        p.moveTo(-w * 0.05f, h * 0.55f);
        p.cubicTo(w * 0.30f, h * 0.49f, w * 0.66f, h * 0.61f, w * 1.05f, h * 0.52f);
        canvas.drawPath(p, road);
        canvas.drawPath(p, roadLine);

        p.reset();
        p.moveTo(-w * 0.05f, h * 0.86f);
        p.cubicTo(w * 0.35f, h * 0.80f, w * 0.70f, h * 0.92f, w * 1.05f, h * 0.83f);
        canvas.drawPath(p, road);
        canvas.drawPath(p, roadLine);

        p.reset();
        p.moveTo(w * 0.20f, -h * 0.05f);
        p.cubicTo(w * 0.16f, h * 0.30f, w * 0.26f, h * 0.68f, w * 0.19f, h * 1.05f);
        canvas.drawPath(p, road);
        canvas.drawPath(p, roadLine);

        p.reset();
        p.moveTo(w * 0.50f, -h * 0.05f);
        p.cubicTo(w * 0.56f, h * 0.30f, w * 0.46f, h * 0.66f, w * 0.52f, h * 1.05f);
        canvas.drawPath(p, road);
        canvas.drawPath(p, roadLine);

        p.reset();
        p.moveTo(w * 0.79f, -h * 0.05f);
        p.cubicTo(w * 0.73f, h * 0.32f, w * 0.84f, h * 0.70f, w * 0.80f, h * 1.05f);
        canvas.drawPath(p, road);
        canvas.drawPath(p, roadLine);
    }

    private void drawRoute(Canvas canvas, float w, float h) {
        if (routePath.isEmpty()) buildPath(w, h);
        int routeAlpha = navActive ? 255 : 80;
        route.setAlpha(routeAlpha);
        routeGlow.setAlpha(navActive ? 120 : 40);
        canvas.drawPath(routePath, routeGlow);
        canvas.drawPath(routePath, route);

        // Inicio
        marker.setColor(0xFF0B1118);
        canvas.drawCircle(w * 0.09f, h * 0.92f, 11f * density, marker);
        marker.setColor(accent);
        canvas.drawCircle(w * 0.09f, h * 0.92f, 5f * density, marker);

        // Destino (bandera)
        float dx = w * 0.91f;
        float dy = h * 0.18f;
        marker.setColor(0xFF0B1118);
        canvas.drawCircle(dx, dy, 12f * density, marker);
        marker.setColor(Ui.AMBER);
        canvas.drawCircle(dx, dy, 5f * density, marker);

        if (routePath.isEmpty()) return;
        float len = measure.getLength();
        if (len <= 0) return;
        float[] pos = new float[2];
        float[] tan = new float[2];
        float t = navActive ? 0.46f + 0.015f * (float) Math.sin(phase) : 0.46f;
        if (measure.getPosTan(len * t, pos, tan)) {
            float angle = (float) Math.toDegrees(Math.atan2(tan[1], tan[0]));
            canvas.save();
            canvas.translate(pos[0], pos[1]);
            if (navActive) {
                float pulse = (phase * 0.45f) % 1f;
                marker.setColor(Ui.withAlpha(accent, (int) (60 * (1f - pulse))));
                canvas.drawCircle(0, 0, (14f + pulse * 24f) * density, marker);
            }
            canvas.rotate(angle + 90f);
            marker.setColor(0xFFFFFFFF);
            marker.setShadowLayer(8f * density, 0, 2f * density, 0xAA000000);
            rect.set(-7f * density, -10f * density, 7f * density, 10f * density);
            canvas.drawRoundRect(rect, 4f * density, 4f * density, marker);
            marker.clearShadowLayer();
            marker.setColor(accent);
            rect.set(-4f * density, -7f * density, 4f * density, -1f * density);
            canvas.drawRoundRect(rect, 2f * density, 2f * density, marker);
            canvas.restore();
        }
    }

    private void drawCompass(Canvas canvas, float w, float h) {
        float cx = w - 26f * density;
        float cy = 26f * density;
        marker.setColor(0x55000000);
        canvas.drawCircle(cx, cy, 15f * density, marker);
        marker.setColor(0x88FFFFFF);
        canvas.drawCircle(cx, cy, 1.5f * density, marker);
        textPaint.setColor(0x99FFFFFF);
        textPaint.setTextSize(9f * density);
        textPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("N", cx, cy - 6f * density, textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(0x33E2E8F0);
        textPaint.setTextSize(9f * density);
        textPaint.setShadowLayer(0, 0, 0, Color.TRANSPARENT);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (navActive) post(tick);
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }
}
