package com.hernandez.carlauncher;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Utilidades visuales compartidas. */
public final class Ui {

    public static final int BG = 0xFF080C11;
    public static final int BG_TOP = 0xFF0B1118;
    public static final int BG_BOTTOM = 0xFF070A0E;
    public static final int CARD = 0xFF111A23;
    public static final int CARD_2 = 0xFF16222D;
    public static final int TEXT = 0xFFF8FAFC;
    public static final int DIM = 0xFF94A3B8;
    public static final int MUTED = 0xFF64748B;
    public static final int ACCENT = 0xFF38BDF8;
    public static final int ACCENT_DARK = 0xFF0E7490;
    public static final int AMBER = 0xFFF59E0B;
    public static final int GREEN = 0xFF34D399;
    public static final int RED = 0xFFF87171;
    public static final int ON_ACCENT = 0xFF04121A;

    private Ui() {
    }

    public static int dp(Context c, float value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    public static TextView text(Context c, String value, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif",
                bold ? Typeface.NORMAL : Typeface.NORMAL));
        t.setIncludeFontPadding(false);
        return t;
    }

    public static TextView label(Context c, String value, float sp, int color) {
        TextView t = text(c, value, sp, color, false);
        t.setLetterSpacing(0.08f);
        return t;
    }

    public static GradientDrawable rounded(Context c, int fill, float radiusDp) {
        return rounded(c, fill, radiusDp, 0, 0);
    }

    public static GradientDrawable rounded(Context c, int fill, float radiusDp,
                                           int strokeColor, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (strokeDp > 0) g.setStroke(dp(c, strokeDp), strokeColor);
        return g;
    }

    public static GradientDrawable gradient(Context c, int[] colors,
                                            GradientDrawable.Orientation orientation,
                                            float radiusDp) {
        GradientDrawable g = new GradientDrawable(orientation, colors);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    public static GradientDrawable circle(Context c, int fill) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(fill);
        return g;
    }

    public static GradientDrawable circle(Context c, int fill, int strokeColor, float strokeDp) {
        GradientDrawable g = circle(c, fill);
        if (strokeDp > 0) g.setStroke(dp(c, strokeDp), strokeColor);
        return g;
    }

    public static RippleDrawable ripple(Context c, Drawable content, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null);
    }

    public static ImageView icon(Context c, int res, int sizeDp, int tint) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(res);
        if (tint != 0) iv.setColorFilter(tint);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setLayoutParams(new ViewGroup.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return iv;
    }

    public static Bitmap renderIcon(Drawable d, int sizePx) {
        if (d == null || sizePx <= 0) return null;
        try {
            Bitmap bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bmp);
            d.setBounds(0, 0, sizePx, sizePx);
            d.draw(canvas);
            return bmp;
        } catch (Throwable t) {
            return null;
        }
    }

    public static void focusScale(final View v) {
        v.setFocusable(true);
        v.setFocusableInTouchMode(true);
        v.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View view, boolean has) {
                view.animate().scaleX(has ? 1.04f : 1f).scaleY(has ? 1.04f : 1f)
                        .setDuration(120).start();
            }
        });
    }

    public static void pressScale(final View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View view, android.view.MotionEvent event) {
                if (event.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                    view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(80).start();
                } else if (event.getAction() == android.view.MotionEvent.ACTION_UP
                        || event.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(110).start();
                }
                return false;
            }
        });
    }

    public static LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b,
                                               Context c) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return p;
    }

    public static LinearLayout row(Context c) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    public static LinearLayout column(Context c) {
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        return col;
    }

    public static View spacer(Context c, int widthDp, int heightDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, widthDp), dp(c, heightDp)));
        return v;
    }

    public static View flexSpacer(Context c) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        return v;
    }

    public static TextView chip(Context c, String value, int textColor, int bgColor,
                                float radiusDp) {
        TextView t = text(c, value, 10, textColor, true);
        t.setLetterSpacing(0.08f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 9), dp(c, 4), dp(c, 9), dp(c, 4));
        t.setBackground(rounded(c, bgColor, radiusDp));
        return t;
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    public static int mix(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int ar = Color.red(a), ag = Color.green(a), ab = Color.blue(a);
        int br = Color.red(b), bg = Color.green(b), bb = Color.blue(b);
        return Color.rgb((int) (ar + (br - ar) * t), (int) (ag + (bg - ag) * t),
                (int) (ab + (bb - ab) * t));
    }
}
