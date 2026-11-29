package com.hernandez.carlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** Barras animadas que acompañan a la radio cuando está sonando. */
public class WaveformView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private boolean playing;
    private float phase;
    private int color = Ui.ACCENT;
    private int bars = 7;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!playing || !isAttachedToWindow()) return;
            phase += 0.18f;
            invalidate();
            postDelayed(this, 65L);
        }
    };

    public WaveformView(Context context) {
        super(context);
        init();
    }

    public WaveformView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        paint.setColor(color);
    }

    public void setPlaying(boolean value) {
        if (playing == value) return;
        playing = value;
        removeCallbacks(tick);
        if (playing) post(tick);
        invalidate();
    }

    public void setColor(int value) {
        color = value;
        paint.setColor(value);
        invalidate();
    }

    public void setBars(int count) {
        bars = Math.max(3, count);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float gap = w / (bars * 2.4f);
        float barW = Math.max(2f, (w - gap * (bars - 1)) / bars);
        float base = h;
        for (int i = 0; i < bars; i++) {
            float level = playing
                    ? 0.28f + 0.72f * (0.5f + 0.5f * (float) Math.sin(phase + i * 0.72f))
                    : 0.18f;
            float barH = Math.max(3f, h * level);
            float left = i * (barW + gap);
            rect.set(left, base - barH, left + barW, base);
            paint.setColor(color);
            paint.setAlpha(playing ? 220 : 90);
            canvas.drawRoundRect(rect, barW / 2f, barW / 2f, paint);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (playing) post(tick);
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }
}
