package com.hernandez.carlauncher;

import android.Manifest;
import android.app.Activity;
import android.app.AppOpsManager;
import android.app.Dialog;
import android.app.NotificationManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Hernandez Launcher — launcher de coche para pantalla de 9" (MTK, Android 15).
 */
public class MainActivity extends Activity {

    private static final String TAG = "HernandezLauncher";
    private static final int REQ_BT = 101;
    private static final int REQ_NOTIFICATIONS = 102;
    private static final long WAZE_BG_MS = 5L * 60L * 1000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<AppEntry> apps = new ArrayList<>();
    private final Map<String, Long> usage = new HashMap<>();

    private SimpleDateFormat timeFmt;
    private SimpleDateFormat dateFmt;

    private RadioController radio;
    private RadioState radioState = new RadioState();
    private ObdState obdState = new ObdState();
    private long wazeBackgroundUntil;
    private String lastRadioSignature = "";
    private boolean demoMode;
    private NotificationStore.Snapshot demoWaze;

    private boolean startObdAfterPermission;
    private boolean pickObdAfterPermission;
    private boolean scanAfterPermission;
    private boolean obdSuppressed;

    private Dialog appsDialog;
    private Dialog settingsDialog;
    private Dialog obdDeviceDialog;
    private LinearLayout settingsBody;

    private TextView clockView;
    private TextView dateView;
    private TextView topPermChip;
    private TextView topObdChip;

    private FrameLayout radioCard;
    private TextView radioFreq;
    private TextView radioUnit;
    private TextView radioStation;
    private TextView radioDetail;
    private TextView radioLive;
    private View radioLiveDot;
    private TextView radioBand;
    private TextView radioHint;
    private ImageView radioPlayIcon;
    private WaveformView radioWave;

    private RouteMapView mapView;
    private TextView navInstruction;
    private TextView navDetail;
    private TextView navDistance;
    private TextView navDuration;
    private TextView navEta;
    private TextView navStatus;
    private TextView navBgChip;
    private TextView navUpdated;
    private TextView navPrimary;
    private TextView navSecondary;
    private TextView navPerm;
    private LinearLayout navChips;

    private TextView obdStatus;
    private View obdStatusDot;
    private TextView obdSpeed;
    private TextView obdDevice;
    private TextView obdAction;
    private TextView obdCoolant;
    private TextView obdVolt;
    private TextView obdThrottle;
    private TextView obdDtc;
    private GaugeView obdGauge;

    private LinearLayout dockApps;

    private boolean pkgReceiverRegistered;
    private final BroadcastReceiver pkgReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            refreshAppsIfNeeded();
        }
    };

    private String appsSignature = "";

    // Escaneo de dispositivos OBD
    private BluetoothLeScanner bleScanner;
    private ScanCallback scanCallback;
    private BroadcastReceiver discoveryReceiver;
    private boolean scanning;
    private LinearLayout scanList;
    private Map<String, String> scanDevices;
    private TextView scanButton;

    private final NotificationStore.Listener storeListener = new NotificationStore.Listener() {
        @Override public void onNotificationStoreChanged() {
            if (demoMode) {
                updateNavCard();
                return;
            }
            NotificationStore.Snapshot snap = NotificationStore.getRadio();
            String sig = snap == null ? "" : snap.signature();
            if (!sig.equals(lastRadioSignature)) {
                lastRadioSignature = sig;
                if (radio != null) radio.refresh();
            }
            updateNavCard();
            updateTopStatus();
        }
    };

    private final ObdBus.Listener obdListener = new ObdBus.Listener() {
        @Override public void onObdState(ObdState state) {
            if (demoMode) return;
            obdState = state;
            updateObdCard();
            updateTopStatus();
        }
    };

    private final RadioController.Listener radioListener = new RadioController.Listener() {
        @Override public void onRadioChanged() {
            if (demoMode) return;
            if (radio != null) radioState = radio.getState();
            updateRadioCard();
            updateTopStatus();
        }
    };

    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            updateClock();
            handler.postDelayed(this, 15000L);
        }
    };

    private final Runnable uiTick = new Runnable() {
        @Override public void run() {
            updateWazeBgChip();
            updateTopStatus();
            updateNavUpdated();
            handler.postDelayed(this, 1000L);
        }
    };

    // ---------------------------------------------------------------- ciclo de vida

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        demoMode = getIntent() != null && getIntent().getBooleanExtra("demo", false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        hideSystemUi();

        timeFmt = new SimpleDateFormat(
                android.text.format.DateFormat.is24HourFormat(this) ? "HH:mm" : "h:mm a",
                Locale.getDefault());
        dateFmt = new SimpleDateFormat("EEE d MMM", new Locale("es", "ES"));

        loadApps();
        loadUsage();
        radio = new RadioController(this, radioListener);
        radioState = radio.getState();
        obdState = ObdBus.get();

        buildRoot();
        refreshAll();
        if (demoMode) applyDemo();

        handler.post(clockTick);
        handler.post(uiTick);
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                maybeShowWelcome();
            }
        }, 700L);
    }

    @Override
    protected void onStart() {
        super.onStart();
        NotificationStore.addListener(storeListener);
        ObdBus.addListener(obdListener);
        if (radio != null) radio.start();
        refreshAll();
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemUi();
        registerPkgReceiver();
        refreshAppsIfNeeded();
        if (radio != null && !demoMode) radio.refresh();
        refreshAll();
        if (settingsDialog != null && settingsDialog.isShowing() && settingsBody != null) {
            fillSettings(settingsBody);
        }
        autoConnectObd();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (pkgReceiverRegistered) {
            try {
                unregisterReceiver(pkgReceiver);
            } catch (Throwable ignored) {
            }
            pkgReceiverRegistered = false;
        }
    }

    @Override
    protected void onStop() {
        if (radio != null) radio.stop();
        NotificationStore.removeListener(storeListener);
        ObdBus.removeListener(obdListener);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (radio != null) radio.stop();
        stopScan();
        dismissDialog(appsDialog);
        dismissDialog(settingsDialog);
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null && intent.hasExtra("demo")) {
            demoMode = intent.getBooleanExtra("demo", false);
            if (demoMode) applyDemo();
            else refreshAll();
        }
        refreshAll();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (appsDialog != null && appsDialog.isShowing()) {
                appsDialog.dismiss();
                return true;
            }
            if (settingsDialog != null && settingsDialog.isShowing()) {
                settingsDialog.dismiss();
                return true;
            }
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            showSettings();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_RUNNING_LOW && appsDialog == null) {
            // Los iconos se reconstruyen al abrir la bandeja; aquí liberamos solo si hace falta.
        }
    }

    private void hideSystemUi() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                Window w = getWindow();
                w.setDecorFitsSystemWindows(false);
                WindowInsetsController c = w.getInsetsController();
                if (c != null) {
                    c.hide(WindowInsets.Type.systemBars());
                    c.setSystemBarsBehavior(
                            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            }
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------------- construcción

    private void buildRoot() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Ui.BG_TOP, Ui.BG_BOTTOM}));
        setContentView(root);

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 12));
        root.addView(main, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        main.addView(buildTopBar(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54)));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.HORIZONTAL);
        main.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        content.addView(left, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 0.43f));
        left.addView(buildRadioCard(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.53f));
        View gap = new View(this);
        left.addView(gap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 12)));
        left.addView(buildObdCard(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.47f));

        FrameLayout rightWrap = new FrameLayout(this);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 0.57f);
        rlp.setMargins(Ui.dp(this, 12), 0, 0, 0);
        content.addView(rightWrap, rlp);
        rightWrap.addView(buildNavCard(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        main.addView(buildDock(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 74)));
        View bottomGap = new View(this);
        main.addView(bottomGap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 6)));
    }

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout logo = new FrameLayout(this);
        logo.setBackground(Ui.gradient(this, new int[]{Ui.ACCENT, 0xFF0EA5E9},
                GradientDrawable.Orientation.TL_BR, 12));
        ImageView car = Ui.icon(this, R.drawable.ic_car, 19, Ui.ON_ACCENT);
        logo.addView(car, new FrameLayout.LayoutParams(Ui.dp(this, 19), Ui.dp(this, 19),
                Gravity.CENTER));
        bar.addView(logo, new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34)));

        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        brand.setPadding(Ui.dp(this, 10), 0, 0, 0);
        TextView name = Ui.text(this, "HERNÁNDEZ", 17, Ui.TEXT, true);
        name.setLetterSpacing(0.04f);
        TextView sub = Ui.label(this, "LAUNCHER", 8, Ui.ACCENT);
        brand.addView(name);
        brand.addView(sub);
        bar.addView(brand);

        bar.addView(Ui.flexSpacer(this));

        topPermChip = topChip("CONFIGURAR", Ui.AMBER);
        topPermChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showPermissionsDialog(); }
        });
        bar.addView(topPermChip, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                Ui.dp(this, 30), 0, 0, 10, 0, this));

        topObdChip = topChip("OBD", Ui.MUTED);
        topObdChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (obdState.connected) showSettings();
                else connectObd();
            }
        });
        bar.addView(topObdChip, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                Ui.dp(this, 30), 0, 0, 14, 0, this));

        LinearLayout clockBox = new LinearLayout(this);
        clockBox.setOrientation(LinearLayout.VERTICAL);
        clockBox.setGravity(Gravity.END);
        clockView = Ui.text(this, "--:--", 20, Ui.TEXT, true);
        dateView = Ui.text(this, "", 9, Ui.DIM, false);
        clockView.setGravity(Gravity.END);
        dateView.setGravity(Gravity.END);
        clockBox.addView(clockView);
        clockBox.addView(dateView);
        bar.addView(clockBox, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 10, 0, this));

        FrameLayout gear = new FrameLayout(this);
        gear.setBackground(Ui.ripple(this, Ui.circle(this, 0x18FFFFFF), 0x33FFFFFF));
        gear.addView(Ui.icon(this, R.drawable.ic_settings, 20, Ui.TEXT),
                new FrameLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20), Gravity.CENTER));
        gear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showSettings(); }
        });
        Ui.focusScale(gear);
        Ui.pressScale(gear);
        bar.addView(gear, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));

        updateClock();
        return bar;
    }

    private TextView topChip(String text, int color) {
        TextView t = Ui.text(this, "●  " + text, 9, color, true);
        t.setLetterSpacing(0.05f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(this, 10), Ui.dp(this, 5), Ui.dp(this, 10), Ui.dp(this, 5));
        t.setBackground(Ui.rounded(this, 0x1AFFFFFF, 20));
        Ui.focusScale(t);
        Ui.pressScale(t);
        return t;
    }

    private View buildRadioCard() {
        radioCard = new FrameLayout(this);
        radioCard.setBackground(Ui.gradient(this,
                new int[]{0xFF102C37, 0xFF0B1B26},
                GradientDrawable.Orientation.TL_BR, 20));
        radioCard.setClipToOutline(true);
        radioCard.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (radio != null) radio.openRadio();
            }
        });

        // Halo decorativo
        View halo = new View(this);
        halo.setBackground(Ui.circle(this, 0x1438BDF8));
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(
                Ui.dp(this, 150), Ui.dp(this, 150));
        hlp.gravity = Gravity.TOP | Gravity.END;
        hlp.topMargin = Ui.dp(this, -54);
        hlp.rightMargin = Ui.dp(this, -34);
        radioCard.addView(halo, hlp);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.dp(this, 18), Ui.dp(this, 14),
                Ui.dp(this, 18), Ui.dp(this, 13));
        radioCard.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout live = new LinearLayout(this);
        live.setOrientation(LinearLayout.HORIZONTAL);
        live.setGravity(Gravity.CENTER_VERTICAL);
        live.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 9), Ui.dp(this, 4));
        live.setBackground(Ui.rounded(this, 0x2234D399, 20));
        radioLiveDot = new View(this);
        radioLiveDot.setBackground(Ui.circle(this, Ui.GREEN));
        live.addView(radioLiveDot, new LinearLayout.LayoutParams(
                Ui.dp(this, 6), Ui.dp(this, 6)));
        radioLive = Ui.text(this, "EN VIVO", 8, Ui.GREEN, true);
        radioLive.setLetterSpacing(0.1f);
        radioLive.setPadding(Ui.dp(this, 5), 0, 0, 0);
        live.addView(radioLive);
        top.addView(live);

        radioBand = Ui.chip(this, "FM", Ui.ACCENT, 0x1F38BDF8, 20);
        top.addView(radioBand, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 8, 0, 0, 0, this));

        top.addView(Ui.flexSpacer(this));

        LinearLayout open = new LinearLayout(this);
        open.setOrientation(LinearLayout.HORIZONTAL);
        open.setGravity(Gravity.CENTER_VERTICAL);
        open.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4));
        open.setBackground(Ui.ripple(this, Ui.rounded(this, 0x18FFFFFF, 16), 0x33FFFFFF));
        TextView openText = Ui.text(this, "ABRIR", 8, Ui.ACCENT, true);
        openText.setLetterSpacing(0.08f);
        open.addView(openText);
        open.addView(Ui.icon(this, R.drawable.ic_chevron_right, 12, Ui.ACCENT),
                new LinearLayout.LayoutParams(Ui.dp(this, 12), Ui.dp(this, 12)));
        open.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (radio != null) radio.openRadio();
            }
        });
        top.addView(open);
        content.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout middle = new LinearLayout(this);
        middle.setOrientation(LinearLayout.VERTICAL);
        middle.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout freqRow = new LinearLayout(this);
        freqRow.setOrientation(LinearLayout.HORIZONTAL);
        freqRow.setGravity(Gravity.BOTTOM);
        radioFreq = Ui.text(this, "—", 49, Ui.TEXT, true);
        radioFreq.setLetterSpacing(-0.02f);
        radioFreq.setSingleLine(true);
        radioFreq.setMaxLines(1);
        freqRow.addView(radioFreq);
        radioUnit = Ui.text(this, "", 11, Ui.DIM, true);
        radioUnit.setPadding(Ui.dp(this, 7), 0, 0, Ui.dp(this, 10));
        freqRow.addView(radioUnit);
        freqRow.addView(Ui.flexSpacer(this));
        radioWave = new WaveformView(this);
        radioWave.setBars(7);
        freqRow.addView(radioWave, new LinearLayout.LayoutParams(
                Ui.dp(this, 76), Ui.dp(this, 34)));
        middle.addView(freqRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        radioStation = Ui.text(this, "Radio nativa", 18, Ui.TEXT, true);
        radioStation.setSingleLine(true);
        radioStation.setEllipsize(TextUtils.TruncateAt.END);
        middle.addView(radioStation, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 0, 1, this));
        radioDetail = Ui.text(this, "Configura la emisora en Ajustes", 10, Ui.DIM, false);
        radioDetail.setSingleLine(true);
        radioDetail.setEllipsize(TextUtils.TruncateAt.END);
        middle.addView(radioDetail);
        content.addView(middle, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        View prev = circleButton(R.drawable.ic_skip_previous, 40, 0x1FFFFFFF,
                Ui.TEXT, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (radio != null) radio.previous();
                        tap();
                    }
                });
        bottom.addView(prev);
        FrameLayout play = new FrameLayout(this);
        play.setBackground(Ui.ripple(this, Ui.circle(this, Ui.ACCENT), 0x5504121A));
        radioPlayIcon = Ui.icon(this, R.drawable.ic_play, 23, Ui.ON_ACCENT);
        play.addView(radioPlayIcon, new FrameLayout.LayoutParams(
                Ui.dp(this, 23), Ui.dp(this, 23), Gravity.CENTER));
        play.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (radio != null) radio.togglePlay();
                tap();
            }
        });
        Ui.focusScale(play);
        Ui.pressScale(play);
        bottom.addView(play, Ui.lp(Ui.dp(this, 53), Ui.dp(this, 53), 10, 0, 10, 0, this));
        View next = circleButton(R.drawable.ic_skip_next, 40, 0x1FFFFFFF,
                Ui.TEXT, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (radio != null) radio.next();
                        tap();
                    }
                });
        bottom.addView(next);

        radioHint = Ui.text(this, "Sintonizando la radio nativa", 9, Ui.MUTED, false);
        radioHint.setPadding(Ui.dp(this, 14), 0, 0, 0);
        radioHint.setSingleLine(true);
        radioHint.setEllipsize(TextUtils.TruncateAt.END);
        bottom.addView(radioHint, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        content.addView(bottom, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return radioCard;
    }

    private View circleButton(int icon, int sizeDp, int bg, int tint,
                              View.OnClickListener listener) {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(Ui.ripple(this, Ui.circle(this, bg), 0x33FFFFFF));
        ImageView iv = Ui.icon(this, icon, 19, tint);
        f.addView(iv, new FrameLayout.LayoutParams(Ui.dp(this, 19), Ui.dp(this, 19),
                Gravity.CENTER));
        f.setOnClickListener(listener);
        Ui.focusScale(f);
        Ui.pressScale(f);
        f.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, sizeDp),
                Ui.dp(this, sizeDp)));
        return f;
    }

    private View buildObdCard() {
        FrameLayout card = new FrameLayout(this);
        card.setBackground(Ui.gradient(this,
                new int[]{0xFF121B25, 0xFF0D141C},
                GradientDrawable.Orientation.TL_BR, 20));
        card.setClipToOutline(true);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.dp(this, 16), Ui.dp(this, 13),
                Ui.dp(this, 16), Ui.dp(this, 12));
        card.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.icon(this, R.drawable.ic_car, 15, Ui.ACCENT));
        TextView title = Ui.label(this, "OBD-II", 9, Ui.TEXT);
        title.setPadding(Ui.dp(this, 7), 0, 0, 0);
        top.addView(title);
        obdStatusDot = new View(this);
        obdStatusDot.setBackground(Ui.circle(this, Ui.MUTED));
        top.addView(obdStatusDot, Ui.lp(Ui.dp(this, 6), Ui.dp(this, 6), 12, 0, 5, 0, this));
        obdStatus = Ui.text(this, "Desconectado", 8, Ui.DIM, false);
        obdStatus.setSingleLine(true);
        obdStatus.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(obdStatus);
        top.addView(Ui.flexSpacer(this));
        obdAction = Ui.text(this, "CONECTAR", 8, Ui.ON_ACCENT, true);
        obdAction.setLetterSpacing(0.06f);
        obdAction.setPadding(Ui.dp(this, 10), Ui.dp(this, 5),
                Ui.dp(this, 10), Ui.dp(this, 5));
        obdAction.setBackground(Ui.rounded(this, Ui.ACCENT, 14));
        obdAction.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (obdState.connected || obdState.connecting) showSettings();
                else connectObd();
            }
        });
        Ui.focusScale(obdAction);
        Ui.pressScale(obdAction);
        top.addView(obdAction);
        content.addView(top);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        body.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout speedRow = new LinearLayout(this);
        speedRow.setOrientation(LinearLayout.HORIZONTAL);
        speedRow.setGravity(Gravity.BOTTOM);
        obdSpeed = Ui.text(this, "—", 46, Ui.TEXT, true);
        speedRow.addView(obdSpeed);
        TextView kmh = Ui.text(this, "km/h", 10, Ui.DIM, true);
        kmh.setPadding(Ui.dp(this, 5), 0, 0, Ui.dp(this, 8));
        speedRow.addView(kmh);
        left.addView(speedRow);
        obdDevice = Ui.text(this, "Sin adaptador", 9, Ui.DIM, false);
        obdDevice.setSingleLine(true);
        obdDevice.setEllipsize(TextUtils.TruncateAt.END);
        left.addView(obdDevice, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 0, 0, this));
        body.addView(left, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        obdGauge = new GaugeView(this);
        obdGauge.setMax(7000);
        obdGauge.setLabels("RPM", "MOTOR");
        body.addView(obdGauge, new LinearLayout.LayoutParams(
                Ui.dp(this, 104), Ui.dp(this, 104)));
        content.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.setGravity(Gravity.CENTER_VERTICAL);
        obdCoolant = stat(stats, "REFRIG.", "—");
        obdVolt = stat(stats, "BATERÍA", "—");
        obdThrottle = stat(stats, "ACELER.", "—");
        obdDtc = stat(stats, "DTC", "—");
        obdDtc.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (obdState.connected) {
                    startServiceAction(ObdService.ACTION_DTC_READ);
                    Toast.makeText(MainActivity.this, "Leyendo códigos DTC…",
                            Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(MainActivity.this, "Conecta el VLinker primero",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });
        content.addView(stats, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return card;
    }

    private TextView stat(LinearLayout parent, String label, String value) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setPadding(0, Ui.dp(this, 4), Ui.dp(this, 8), 0);
        TextView l = Ui.label(this, label, 7, Ui.MUTED);
        l.setSingleLine(true);
        TextView v = Ui.text(this, value, 11, Ui.TEXT, true);
        v.setSingleLine(true);
        cell.addView(l);
        cell.addView(v);
        cell.setTag(v);
        parent.addView(cell, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return v;
    }

    private View buildNavCard() {
        FrameLayout card = new FrameLayout(this);
        card.setBackground(Ui.rounded(this, 0xFF0C1720, 20));
        card.setClipToOutline(true);

        mapView = new RouteMapView(this);
        card.addView(mapView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Ui.dp(this, 14), Ui.dp(this, 12),
                Ui.dp(this, 14), 0);

        LinearLayout wazePill = new LinearLayout(this);
        wazePill.setOrientation(LinearLayout.HORIZONTAL);
        wazePill.setGravity(Gravity.CENTER_VERTICAL);
        wazePill.setPadding(Ui.dp(this, 5), Ui.dp(this, 4),
                Ui.dp(this, 11), Ui.dp(this, 4));
        wazePill.setBackground(Ui.rounded(this, 0xE60A1218, 20, 0x1F38BDF8, 1));
        TextView w = Ui.text(this, "W", 11, Ui.ON_ACCENT, true);
        w.setGravity(Gravity.CENTER);
        w.setBackground(Ui.circle(this, Ui.ACCENT));
        wazePill.addView(w, new LinearLayout.LayoutParams(
                Ui.dp(this, 20), Ui.dp(this, 20)));
        TextView waze = Ui.text(this, "Waze", 11, Ui.TEXT, true);
        waze.setPadding(Ui.dp(this, 6), 0, 0, 0);
        wazePill.addView(waze);
        top.addView(wazePill);

        navStatus = Ui.chip(this, "SIN RUTA", Ui.DIM, 0x1AFFFFFF, 20);
        top.addView(navStatus, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 7, 0, 0, 0, this));

        navBgChip = Ui.chip(this, "2º PLANO", Ui.AMBER, 0x22F59E0B, 20);
        navBgChip.setVisibility(View.GONE);
        top.addView(navBgChip, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 6, 0, 0, 0, this));

        top.addView(Ui.flexSpacer(this));
        TextView open = Ui.text(this, "ABRIR", 8, Ui.ACCENT, true);
        open.setLetterSpacing(0.08f);
        open.setPadding(Ui.dp(this, 11), Ui.dp(this, 5),
                Ui.dp(this, 11), Ui.dp(this, 5));
        open.setBackground(Ui.ripple(this, Ui.rounded(this, 0x1F38BDF8, 16), 0x33FFFFFF));
        open.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { launchWaze(false); }
        });
        top.addView(open);

        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.gravity = Gravity.TOP;
        card.addView(top, tlp);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(Ui.dp(this, 18), Ui.dp(this, 50),
                Ui.dp(this, 18), Ui.dp(this, 16));
        bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0xE6080C11, 0xFF080C11}));

        navInstruction = Ui.text(this, "Waze listo para navegar", 23, Ui.TEXT, true);
        navInstruction.setMaxLines(2);
        navInstruction.setEllipsize(TextUtils.TruncateAt.END);
        bottom.addView(navInstruction);

        navDetail = Ui.text(this,
                "Inicia una ruta y aquí verás la próxima maniobra, la distancia y el ETA.",
                10, Ui.DIM, false);
        navDetail.setMaxLines(2);
        navDetail.setEllipsize(TextUtils.TruncateAt.END);
        bottom.addView(navDetail, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 4, 0, 0, this));

        navChips = new LinearLayout(this);
        navChips.setOrientation(LinearLayout.HORIZONTAL);
        navDistance = Ui.chip(this, "", Ui.ACCENT, 0x1F38BDF8, 20);
        navDuration = Ui.chip(this, "", Ui.TEXT, 0x1FFFFFFF, 20);
        navEta = Ui.chip(this, "", Ui.AMBER, 0x22F59E0B, 20);
        navChips.addView(navDistance, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 6, 0, this));
        navChips.addView(navDuration, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 6, 0, this));
        navChips.addView(navEta);
        navChips.setVisibility(View.GONE);
        bottom.addView(navChips, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 9, 0, 0, this));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        navPrimary = actionButton("ABRIR WAZE", true);
        navPrimary.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!wazeInstalled()) openWazeStore();
                else launchWaze(false);
            }
        });
        buttons.addView(navPrimary, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 10, 7, 0, this));
        navSecondary = actionButton("2º PLANO", false);
        navSecondary.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { launchWaze(true); }
        });
        buttons.addView(navSecondary, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 10, 7, 0, this));
        navPerm = actionButton("ACTIVAR AVISOS", false);
        navPerm.setBackground(Ui.rounded(this, 0x22F59E0B, 16, 0x88F59E0B, 1));
        navPerm.setTextColor(Ui.AMBER);
        navPerm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openNotificationAccess(); }
        });
        navPerm.setVisibility(View.GONE);
        buttons.addView(navPerm, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 10, 7, 0, this));

        navUpdated = Ui.text(this, "", 8, Ui.MUTED, false);
        buttons.addView(Ui.flexSpacer(this));
        buttons.addView(navUpdated);
        bottom.addView(buttons, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.BOTTOM;
        card.addView(bottom, blp);
        return card;
    }

    private TextView actionButton(String text, boolean accent) {
        TextView t = Ui.text(this, text, 9, accent ? Ui.ON_ACCENT : Ui.TEXT, true);
        t.setLetterSpacing(0.06f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(this, 13), Ui.dp(this, 8),
                Ui.dp(this, 13), Ui.dp(this, 8));
        t.setBackground(Ui.ripple(this,
                Ui.rounded(this, accent ? Ui.ACCENT : 0x14FFFFFF, 16), 0x33FFFFFF));
        Ui.focusScale(t);
        Ui.pressScale(t);
        return t;
    }

    private View buildDock() {
        LinearLayout dock = new LinearLayout(this);
        dock.setOrientation(LinearLayout.HORIZONTAL);
        dock.setGravity(Gravity.CENTER_VERTICAL);
        dock.setPadding(Ui.dp(this, 8), Ui.dp(this, 7),
                Ui.dp(this, 8), Ui.dp(this, 7));
        dock.setBackground(Ui.rounded(this, 0xE60F1821, 18, 0x14FFFFFF, 1));

        LinearLayout appsBtn = dockButton(R.drawable.ic_apps, "APPS", Ui.ON_ACCENT, true);
        appsBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showApps(); }
        });
        dock.addView(appsBtn, new LinearLayout.LayoutParams(
                Ui.dp(this, 68), ViewGroup.LayoutParams.MATCH_PARENT));

        View sep1 = new View(this);
        sep1.setBackgroundColor(0x1AFFFFFF);
        dock.addView(sep1, Ui.lp(1, Ui.dp(this, 34), 8, 0, 8, 0, this));

        dockApps = new LinearLayout(this);
        dockApps.setOrientation(LinearLayout.HORIZONTAL);
        dockApps.setGravity(Gravity.CENTER_VERTICAL);
        dock.addView(dockApps, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        View sep2 = new View(this);
        sep2.setBackgroundColor(0x1AFFFFFF);
        dock.addView(sep2, Ui.lp(1, Ui.dp(this, 34), 8, 0, 8, 0, this));

        LinearLayout settings = dockButton(R.drawable.ic_settings, "AJUSTES", Ui.DIM, false);
        settings.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showSettings(); }
        });
        dock.addView(settings, new LinearLayout.LayoutParams(
                Ui.dp(this, 62), ViewGroup.LayoutParams.MATCH_PARENT));

        rebuildDock();
        return dock;
    }

    private LinearLayout dockButton(int icon, String label, int tint, boolean accent) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.ripple(this,
                Ui.rounded(this, accent ? Ui.ACCENT : 0x00000000, 13), 0x33FFFFFF));
        b.addView(Ui.icon(this, icon, 22, tint));
        TextView t = Ui.text(this, label, 7, accent ? Ui.ON_ACCENT : Ui.DIM, true);
        t.setLetterSpacing(0.05f);
        t.setPadding(0, Ui.dp(this, 3), 0, 0);
        b.addView(t);
        Ui.focusScale(b);
        Ui.pressScale(b);
        return b;
    }

    private void rebuildDock() {
        if (dockApps == null) return;
        dockApps.removeAllViews();
        List<AppEntry> quick = quickApps();
        if (quick.isEmpty()) {
            TextView hint = Ui.text(this, "Abre APPS para ver tus aplicaciones", 9, Ui.MUTED, false);
            hint.setPadding(Ui.dp(this, 8), 0, 0, 0);
            dockApps.addView(hint);
            return;
        }
        for (final AppEntry a : quick) {
            LinearLayout b = new LinearLayout(this);
            b.setOrientation(LinearLayout.VERTICAL);
            b.setGravity(Gravity.CENTER);
            b.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
            b.setBackground(Ui.ripple(this, Ui.rounded(this, 0x00000000, 12), 0x33FFFFFF));
            ImageView iv = new ImageView(this);
            if (a.icon != null) iv.setImageBitmap(a.icon);
            else iv.setImageResource(R.drawable.ic_radio);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            b.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26)));
            TextView t = Ui.text(this, a.label, 7, Ui.DIM, false);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setGravity(Gravity.CENTER);
            t.setMaxWidth(Ui.dp(this, 62));
            t.setPadding(0, Ui.dp(this, 2), 0, 0);
            b.addView(t);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { launch(a); }
            });
            Ui.focusScale(b);
            Ui.pressScale(b);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    Ui.dp(this, 62), ViewGroup.LayoutParams.MATCH_PARENT);
            lp.setMargins(Ui.dp(this, 2), 0, Ui.dp(this, 2), 0);
            dockApps.addView(b, lp);
        }
    }

    // ---------------------------------------------------------------- actualización UI

    private void refreshAll() {
        if (!demoMode) {
            radioState = radio == null ? new RadioState() : radio.getState();
            obdState = ObdBus.get();
        }
        updateClock();
        updateTopStatus();
        updateRadioCard();
        updateObdCard();
        updateNavCard();
        updateWazeBgChip();
        rebuildDock();
    }

    private void updateClock() {
        if (clockView == null) return;
        Date now = new Date();
        clockView.setText(timeFmt.format(now));
        String d = dateFmt.format(now);
        if (d.length() > 0) d = Character.toUpperCase(d.charAt(0)) + d.substring(1);
        dateView.setText(d);
    }

    private void updateTopStatus() {
        if (topObdChip == null) return;
        int dotColor;
        String obdText;
        if (obdState.connected) {
            dotColor = Ui.GREEN;
            obdText = obdState.voltage > 0
                    ? String.format(Locale.US, "OBD %.1fV", obdState.voltage)
                    : "OBD";
        } else if (obdState.connecting) {
            dotColor = Ui.AMBER;
            obdText = "OBD…";
        } else if (obdState.error != null && obdState.error.length() > 0) {
            dotColor = Ui.RED;
            obdText = "OBD";
        } else {
            dotColor = Ui.MUTED;
            obdText = "OBD";
        }
        topObdChip.setText("●  " + obdText);
        topObdChip.setTextColor(dotColor);

        boolean listener = NotificationStore.isListenerEnabled(this);
        if (demoMode) {
            topPermChip.setVisibility(View.GONE);
        } else {
            topPermChip.setVisibility(listener ? View.GONE : View.VISIBLE);
            if (!listener) {
                topPermChip.setText("●  CONFIGURAR");
                topPermChip.setTextColor(Ui.AMBER);
            }
        }
    }

    private void updateRadioCard() {
        if (radioFreq == null) return;
        RadioState s = radioState;
        radioFreq.setText(s.hasFrequency() ? RadioMeta.format(s.frequency) : "—");
        if (s.hasFrequency()) {
            radioUnit.setText("AM".equals(s.band) ? "kHz" : "MHz");
        } else {
            radioUnit.setText(s.online ? "ONLINE" : "");
        }
        radioStation.setText(s.stationLabel());
        radioDetail.setText(s.detailLabel());
        radioBand.setText(s.sourceLabel());
        radioWave.setPlaying(s.playing);
        radioPlayIcon.setImageResource(s.playing ? R.drawable.ic_pause : R.drawable.ic_play);
        radioHint.setText(s.pending ? "Actualizando emisora…"
                : (s.available ? "Toca la tarjeta para abrir la radio"
                               : "Configura la radio en Ajustes"));

        int color;
        String label;
        if (s.online) {
            color = Ui.ACCENT;
            label = s.playing ? "EN LÍNEA" : "EN PAUSA";
        } else if (s.playing) {
            color = Ui.GREEN;
            label = "EN VIVO";
        } else {
            color = Ui.MUTED;
            label = "EN PAUSA";
        }
        radioLive.setText(label);
        radioLive.setTextColor(color);
        radioLiveDot.setBackground(Ui.circle(this, color));
        if (radioLive.getParent() instanceof View) {
            ((View) radioLive.getParent()).setBackground(
                    Ui.rounded(this, Ui.withAlpha(color, 0x22), 20));
        }
        radioBand.setTextColor(s.available ? Ui.ACCENT : Ui.MUTED);
    }

    private void updateObdCard() {
        if (obdSpeed == null) return;
        ObdState s = obdState;
        obdSpeed.setText(s.speed < 0 ? "—" : s.speedText());
        obdGauge.setValue(s.rpm < 0 ? 0 : s.rpm);
        obdCoolant.setText(s.coolant < -50 ? "—" : s.coolantText());
        obdVolt.setText(s.voltage < 0 ? "—" : s.voltageText());
        obdThrottle.setText(s.throttle < 0 ? "—" : s.throttleText());
        if (s.dtcCount < 0) {
            obdDtc.setText("—");
            obdDtc.setTextColor(Ui.TEXT);
        } else {
            obdDtc.setText(s.dtcCount == 0 ? "0" : String.valueOf(s.dtcCount));
            obdDtc.setTextColor(s.dtcCount == 0 ? Ui.GREEN : Ui.RED);
        }
        if (s.deviceName != null && s.deviceName.length() > 0) {
            obdDevice.setText(s.deviceName
                    + (s.protocol != null && s.protocol.length() > 0 ? " · " + s.protocol : ""));
        } else {
            String saved = Prefs.obdName(this);
            obdDevice.setText(saved.length() > 0 ? saved : "Sin adaptador");
        }

        int dotColor;
        String status;
        if (s.connected) {
            dotColor = Ui.GREEN;
            status = "Conectado";
        } else if (s.connecting) {
            dotColor = Ui.AMBER;
            status = "Conectando…";
        } else if (s.error != null && s.error.length() > 0) {
            dotColor = Ui.RED;
            status = s.error;
        } else {
            dotColor = Ui.MUTED;
            status = "Desconectado";
        }
        obdStatus.setText(status);
        obdStatusDot.setBackground(Ui.circle(this, dotColor));

        boolean active = s.connected || s.connecting;
        obdAction.setText(active ? "AJUSTES" : (Prefs.obdAddress(this).length() > 0
                ? "CONECTAR" : "AÑADIR"));
        obdAction.setBackground(Ui.rounded(this, active ? 0x1FFFFFFF : Ui.ACCENT, 14));
        obdAction.setTextColor(active ? Ui.TEXT : Ui.ON_ACCENT);
    }

    private void registerPkgReceiver() {
        if (pkgReceiverRegistered) return;
        try {
            IntentFilter f = new IntentFilter();
            f.addAction(Intent.ACTION_PACKAGE_ADDED);
            f.addAction(Intent.ACTION_PACKAGE_REMOVED);
            f.addAction(Intent.ACTION_PACKAGE_REPLACED);
            f.addAction(Intent.ACTION_PACKAGE_CHANGED);
            f.addDataScheme("package");
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(pkgReceiver, f, Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(pkgReceiver, f);
            }
            pkgReceiverRegistered = true;
        } catch (Throwable ignored) {
        }
    }

    private void updateNavCard() {
        if (navInstruction == null) return;
        boolean listener = demoMode || NotificationStore.isListenerEnabled(this);
        boolean installed = demoMode || wazeInstalled();
        NotificationStore.Snapshot snap = demoMode && demoWaze != null
                ? demoWaze : NotificationStore.getWaze();
        WazeMeta meta = null;
        if (snap != null) {
            meta = WazeMeta.parse(snap.title, snap.text, snap.bigText, snap.subText,
                    snap.ongoing, snap.category);
        }

        navPerm.setVisibility(listener ? View.GONE : View.VISIBLE);
        navSecondary.setVisibility(installed ? View.VISIBLE : View.GONE);
        navChips.setVisibility(View.GONE);
        navUpdated.setText("");
        mapView.setNavActive(false);

        if (!listener) {
            navStatus.setText("AVISOS OFF");
            navStatus.setTextColor(Ui.AMBER);
            navStatus.setBackground(Ui.rounded(this, 0x22F59E0B, 20));
            navInstruction.setText("Activa el acceso a notificaciones");
            navDetail.setText("Así la tarjeta muestra la ruta de Waze y controla la radio nativa.");
            navPrimary.setText("ACTIVAR");
            navPrimary.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openNotificationAccess(); }
            });
            navSecondary.setText("ABRIR WAZE");
            navSecondary.setVisibility(installed ? View.VISIBLE : View.GONE);
            navSecondary.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { launchWaze(false); }
            });
            navUpdated.setText("Waze · información");
            return;
        }

        if (!installed) {
            navStatus.setText("SIN WAZE");
            navStatus.setTextColor(Ui.DIM);
            navStatus.setBackground(Ui.rounded(this, 0x1AFFFFFF, 20));
            navInstruction.setText("Waze no está instalado");
            navDetail.setText("Instálalo para ver la próxima maniobra, la distancia y el ETA en el launcher.");
            navPrimary.setText("INSTALAR WAZE");
            navPrimary.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openWazeStore(); }
            });
            navSecondary.setVisibility(View.GONE);
            return;
        }

        navPrimary.setText("ABRIR WAZE");
        navPrimary.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { launchWaze(false); }
        });
        navSecondary.setText("2º PLANO");
        navSecondary.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { launchWaze(true); }
        });

        if (snap == null || meta == null || !meta.hasData()) {
            navStatus.setText("SIN RUTA");
            navStatus.setTextColor(Ui.DIM);
            navStatus.setBackground(Ui.rounded(this, 0x1AFFFFFF, 20));
            navInstruction.setText("Waze listo para navegar");
            navDetail.setText("Inicia una ruta y aquí verás la próxima maniobra, la distancia y el ETA.");
            navUpdated.setText("Waze · en espera");
            return;
        }

        mapView.setNavActive(meta.active);
        navStatus.setText(meta.active ? "EN NAVEGACIÓN" : "Waze");
        navStatus.setTextColor(meta.active ? Ui.GREEN : Ui.DIM);
        navStatus.setBackground(Ui.rounded(this,
                meta.active ? 0x2234D399 : 0x1AFFFFFF, 20));
        navInstruction.setText(meta.instruction.length() > 0
                ? meta.instruction : "Navegando con Waze");
        String detail = meta.detail;
        if (wazeBackgroundUntil > System.currentTimeMillis()) {
            detail = detail.length() > 0 ? detail + " · en segundo plano" : "Waze en segundo plano";
        }
        navDetail.setText(detail.length() > 0 ? detail : "Ruta activa en Waze");
        navChips.setVisibility(View.VISIBLE);
        setChip(navDistance, meta.distance, Ui.ACCENT, 0x1F38BDF8);
        setChip(navDuration, meta.duration, Ui.TEXT, 0x1FFFFFFF);
        setChip(navEta, meta.eta.length() > 0 ? "ETA " + meta.eta : "",
                Ui.AMBER, 0x22F59E0B);
        navUpdated.setText("hace " + age(snap.capturedAt));
    }

    private void setChip(TextView chip, String text, int color, int bg) {
        if (text == null || text.length() == 0) {
            chip.setVisibility(View.GONE);
            return;
        }
        chip.setVisibility(View.VISIBLE);
        chip.setText(text);
        chip.setTextColor(color);
        chip.setBackground(Ui.rounded(this, bg, 20));
    }

    private void updateNavUpdated() {
        if (navUpdated == null) return;
        NotificationStore.Snapshot snap = demoMode && demoWaze != null
                ? demoWaze : NotificationStore.getWaze();
        if (snap != null) {
            navUpdated.setText("hace " + age(snap.capturedAt));
        }
    }

    private String age(long timestamp) {
        if (timestamp <= 0) return "—";
        long seconds = Math.max(0, (System.currentTimeMillis() - timestamp) / 1000L);
        if (seconds < 60) return seconds + " s";
        long minutes = seconds / 60;
        if (minutes < 60) return minutes + " min";
        return (minutes / 60) + " h";
    }

    private void updateWazeBgChip() {
        if (navBgChip == null) return;
        boolean active = wazeBackgroundUntil > System.currentTimeMillis();
        if (!active && wazeBackgroundUntil != 0) {
            wazeBackgroundUntil = 0;
            updateNavCard();
        }
        navBgChip.setVisibility(active ? View.VISIBLE : View.GONE);
    }

    private void tap() {
        try {
            getWindow().getDecorView().performHapticFeedback(
                    android.view.HapticFeedbackConstants.KEYBOARD_TAP);
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------------- apps

    private void loadApps() {
        apps.clear();
        PackageManager pm = getPackageManager();
        List<ResolveInfo> ris = queryLauncherActivities(pm);
        Set<String> seen = new HashSet<>();
        int iconPx = Math.min(160, Math.max(96, Ui.dp(this, 52)));
        for (ResolveInfo ri : ris) {
            if (ri == null || ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg == null || pkg.equals(getPackageName()) || !seen.add(pkg)) continue;
            CharSequence labelCs = ri.loadLabel(pm);
            String label = labelCs == null ? pkg : labelCs.toString();
            Bitmap icon = Ui.renderIcon(ri.loadIcon(pm), iconPx);
            Intent launch = new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(new ComponentName(pkg, ri.activityInfo.name))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            boolean system = ri.activityInfo.applicationInfo != null
                    && (ri.activityInfo.applicationInfo.flags
                        & ApplicationInfo.FLAG_SYSTEM) != 0;
            apps.add(new AppEntry(pkg, label, icon, launch, system,
                    pkg + "/" + ri.activityInfo.name));
        }
        if (apps.isEmpty()) {
            // Respaldo para ROMs que ocultan las actividades de inicio.
            try {
                for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
                    if (ai == null || ai.packageName == null
                            || ai.packageName.equals(getPackageName())
                            || !seen.add(ai.packageName)) continue;
                    Intent launch = pm.getLaunchIntentForPackage(ai.packageName);
                    if (launch == null) continue;
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    String label = ai.loadLabel(pm).toString();
                    Bitmap icon = Ui.renderIcon(ai.loadIcon(pm), iconPx);
                    boolean system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                    apps.add(new AppEntry(ai.packageName, label, icon, launch, system,
                            ai.packageName));
                }
            } catch (Throwable ignored) {
            }
        }
        Collections.sort(apps, new Comparator<AppEntry>() {
            @Override public int compare(AppEntry a, AppEntry b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        appsSignature = signatureOf(ris);
    }

    private List<ResolveInfo> queryLauncherActivities(PackageManager pm) {
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        try {
            return pm.queryIntentActivities(main, 0);
        } catch (Throwable t) {
            return new ArrayList<>();
        }
    }

    private String signatureOf(List<ResolveInfo> ris) {
        List<String> keys = new ArrayList<>();
        if (ris != null) {
            for (ResolveInfo ri : ris) {
                if (ri == null || ri.activityInfo == null) continue;
                keys.add(ri.activityInfo.packageName + "/" + ri.activityInfo.name);
            }
        }
        Collections.sort(keys);
        StringBuilder sb = new StringBuilder();
        for (String k : keys) sb.append(k).append('\n');
        return sb.toString();
    }

    private void refreshAppsIfNeeded() {
        PackageManager pm = getPackageManager();
        List<ResolveInfo> ris = queryLauncherActivities(pm);
        String sig = signatureOf(ris);
        if (sig.equals(appsSignature)) return;
        loadApps();
        loadUsage();
        rebuildDock();
        if (appsDialog != null && appsDialog.isShowing()) {
            appsDialog.dismiss();
            showApps();
        }
    }

    private void loadUsage() {
        usage.clear();
        SharedPreferences sp = getSharedPreferences("recent", MODE_PRIVATE);
        for (AppEntry a : apps) {
            long t = sp.getLong(a.pkg, 0L);
            if (t > 0) usage.put(a.pkg, t);
        }
        try {
            UsageStatsManager usm = (UsageStatsManager)
                    getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm != null) {
                long now = System.currentTimeMillis();
                List<UsageStats> stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY,
                        now - 30L * 24 * 60 * 60 * 1000L, now);
                if (stats != null) {
                    for (UsageStats u : stats) {
                        if (u == null || u.getLastTimeUsed() <= 0) continue;
                        String p = u.getPackageName();
                        Long prev = usage.get(p);
                        if (prev == null || u.getLastTimeUsed() > prev) {
                            usage.put(p, u.getLastTimeUsed());
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private long lastUsed(String pkg) {
        Long t = usage.get(pkg);
        return t == null ? 0 : t;
    }

    private List<AppEntry> recentApps() {
        List<AppEntry> list = new ArrayList<>(apps);
        Collections.sort(list, new Comparator<AppEntry>() {
            @Override public int compare(AppEntry a, AppEntry b) {
                long ta = lastUsed(a.pkg), tb = lastUsed(b.pkg);
                if (ta != tb) return tb > ta ? 1 : -1;
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return list;
    }

    private List<AppEntry> quickApps() {
        List<AppEntry> result = new ArrayList<>();
        Set<String> added = new HashSet<>();
        String radioPkg = Prefs.radioPkg(this);
        AppEntry radioEntry = findApp(radioPkg);
        if (radioEntry == null && radioPkg.length() == 0) {
            for (AppEntry a : apps) {
                if (RadioMeta.looksLikeRadio(a.pkg, a.label)) {
                    radioEntry = a;
                    break;
                }
            }
        }
        if (radioEntry != null) addQuick(result, added, radioEntry);
        addQuickByMatch(result, added, "waze");
        addQuickByMatch(result, added, "phone", "dialer", "teléfono", "telefono", "incall");
        addQuickByMatch(result, added, "spotify", "music", "música", "musica", "audio");
        addQuickByMatch(result, added, "maps", "naveg", "gps", "sygic", "tomtom", "here");
        addQuickByMatch(result, added, "youtube");
        for (AppEntry a : recentApps()) {
            if (result.size() >= 6) break;
            addQuick(result, added, a);
        }
        return result;
    }

    private void addQuickByMatch(List<AppEntry> result, Set<String> added, String... keys) {
        if (result.size() >= 6) return;
        for (AppEntry a : apps) {
            String s = (a.label + " " + a.pkg).toLowerCase(Locale.ROOT);
            for (String key : keys) {
                if (s.contains(key)) {
                    addQuick(result, added, a);
                    return;
                }
            }
        }
    }

    private void addQuick(List<AppEntry> result, Set<String> added, AppEntry a) {
        if (a == null || result.size() >= 6) return;
        if (added.add(a.pkg)) result.add(a);
    }

    private AppEntry findApp(String pkg) {
        if (pkg == null || pkg.length() == 0) return null;
        for (AppEntry a : apps) {
            if (a.pkg.equals(pkg)) return a;
        }
        return null;
    }

    private void launch(AppEntry a) {
        if (a == null) return;
        long now = System.currentTimeMillis();
        usage.put(a.pkg, now);
        getSharedPreferences("recent", MODE_PRIVATE).edit().putLong(a.pkg, now).apply();
        try {
            startActivity(a.launch);
        } catch (Throwable t) {
            Toast.makeText(this, "No se pudo abrir " + a.label, Toast.LENGTH_SHORT).show();
        }
    }

    private void showApps() {
        dismissDialog(appsDialog);
        final Dialog d = baseDialog();
        appsDialog = d;

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(Ui.dp(this, 26), Ui.dp(this, 18),
                Ui.dp(this, 26), Ui.dp(this, 14));
        panel.setBackground(Ui.gradient(this,
                new int[]{0xF20D1620, 0xFA080C11},
                GradientDrawable.Orientation.TOP_BOTTOM, 20));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(this, "APLICACIONES", 22, Ui.TEXT, true);
        title.setLetterSpacing(0.08f);
        header.addView(title);
        header.addView(Ui.flexSpacer(this));

        final EditText search = new EditText(this);
        search.setHint("Buscar app");
        search.setSingleLine(true);
        search.setTextSize(12);
        search.setTextColor(Ui.TEXT);
        search.setHintTextColor(Ui.MUTED);
        search.setBackground(Ui.rounded(this, 0x1AFFFFFF, 18));
        search.setPadding(Ui.dp(this, 15), Ui.dp(this, 7),
                Ui.dp(this, 15), Ui.dp(this, 7));
        search.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_search, 0, 0, 0);
        search.setCompoundDrawablePadding(Ui.dp(this, 8));
        header.addView(search, new LinearLayout.LayoutParams(
                Ui.dp(this, 240), Ui.dp(this, 36)));

        View close = circleButton(R.drawable.ic_close, 36, 0x1FFFFFFF, Ui.TEXT,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { d.dismiss(); }
                });
        header.addView(close, Ui.lp(Ui.dp(this, 36), Ui.dp(this, 36), 10, 0, 0, 0, this));
        panel.addView(header);

        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.addView(body);
        panel.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final Runnable fill = new Runnable() {
            @Override public void run() {
                fillApps(body, search.getText().toString(), d);
            }
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                fill.run();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        fill.run();

        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        plp.setMargins(Ui.dp(this, 26), Ui.dp(this, 18),
                Ui.dp(this, 26), Ui.dp(this, 18));
        FrameLayout content = dialogContent(d);
        if (content != null) content.addView(panel, plp);

        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface dialog) {
                if (appsDialog == d) appsDialog = null;
            }
        });
        d.show();
        search.clearFocus();
    }

    private void fillApps(LinearLayout body, String query, final Dialog d) {
        body.removeAllViews();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);

        List<AppEntry> filtered = new ArrayList<>();
        for (AppEntry a : apps) {
            if (q.length() > 0 && !a.label.toLowerCase(Locale.ROOT).contains(q)
                    && !a.pkg.toLowerCase(Locale.ROOT).contains(q)) continue;
            filtered.add(a);
        }

        if (q.length() == 0) {
            TextView recTitle = Ui.label(this, "RECIENTES", 8, Ui.DIM);
            body.addView(recTitle, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 2, 16, 0, 4, this));
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            hs.addView(row);
            int n = 0;
            for (AppEntry a : recentApps()) {
                if (n >= 8) break;
                row.addView(appCell(a, d, 44, 86), Ui.lp(Ui.dp(this, 84),
                        Ui.dp(this, 86), 0, 0, 8, 0, this));
                n++;
            }
            body.addView(hs);
        }

        TextView allTitle = Ui.label(this,
                q.length() == 0 ? "TODAS LAS APPS" : "RESULTADOS", 8, Ui.DIM);
        body.addView(allTitle, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 2, 14, 0, 4, this));

        GridLayout grid = new GridLayout(this);
        int cols = Math.max(3, (getResources().getDisplayMetrics().widthPixels
                - Ui.dp(this, 120)) / Ui.dp(this, 108));
        grid.setColumnCount(cols);
        body.addView(grid);
        for (AppEntry a : filtered) {
            GridLayout.LayoutParams gp = new GridLayout.LayoutParams();
            gp.width = Ui.dp(this, 102);
            gp.height = Ui.dp(this, 100);
            gp.setMargins(Ui.dp(this, 3), Ui.dp(this, 3),
                    Ui.dp(this, 3), Ui.dp(this, 3));
            grid.addView(appCell(a, d, 48, 100), gp);
        }
        if (filtered.isEmpty()) {
            TextView empty = Ui.text(this, "Sin resultados", 12, Ui.DIM, false);
            empty.setPadding(Ui.dp(this, 4), Ui.dp(this, 12), 0, 0);
            body.addView(empty);
        }
    }

    private View appCell(final AppEntry a, final Dialog d, int iconDp, int cellHeightDp) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setPadding(Ui.dp(this, 5), Ui.dp(this, 9),
                Ui.dp(this, 5), Ui.dp(this, 5));
        cell.setBackground(Ui.ripple(this, Ui.rounded(this, 0x0FFFFFFF, 13), 0x33FFFFFF));
        ImageView iv = new ImageView(this);
        if (a.icon != null) iv.setImageBitmap(a.icon);
        else iv.setImageResource(R.drawable.ic_radio);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        cell.addView(iv, new LinearLayout.LayoutParams(
                Ui.dp(this, iconDp), Ui.dp(this, iconDp)));
        TextView label = Ui.text(this, a.label, 9, Ui.TEXT, false);
        label.setGravity(Gravity.CENTER);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setPadding(0, Ui.dp(this, 5), 0, 0);
        cell.addView(label, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        cell.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                launch(a);
            }
        });
        Ui.focusScale(cell);
        Ui.pressScale(cell);
        return cell;
    }

    // ---------------------------------------------------------------- Waze

    private boolean wazeInstalled() {
        try {
            if (getPackageManager().getLaunchIntentForPackage("com.waze") != null) return true;
            for (AppEntry a : apps) {
                if (a.pkg.startsWith("com.waze")) return true;
                if (a.label.toLowerCase(Locale.ROOT).contains("waze")) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private void launchWaze(boolean background) {
        if (!wazeInstalled()) {
            openWazeStore();
            return;
        }
        try {
            Intent intent = getPackageManager().getLaunchIntentForPackage("com.waze");
            if (intent == null) {
                for (AppEntry a : apps) {
                    if (a.pkg.startsWith("com.waze")
                            || a.label.toLowerCase(Locale.ROOT).contains("waze")) {
                        intent = a.launch;
                        break;
                    }
                }
            }
            if (intent == null) {
                openWazeStore();
                return;
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            if (background) {
                wazeBackgroundUntil = System.currentTimeMillis() + WAZE_BG_MS;
                updateWazeBgChip();
                updateNavCard();
                int delay = Prefs.wazeBackgroundDelay(this);
                handler.postDelayed(new Runnable() {
                    @Override public void run() { returnToLauncher(); }
                }, Math.max(1200, delay));
                Toast.makeText(this,
                        "Waze seguirá en segundo plano. Si no vuelve, pulsa Inicio.",
                        Toast.LENGTH_LONG).show();
            } else {
                wazeBackgroundUntil = 0;
                updateWazeBgChip();
            }
        } catch (Throwable t) {
            Toast.makeText(this, "No se pudo abrir Waze", Toast.LENGTH_SHORT).show();
        }
    }

    private void returnToLauncher() {
        try {
            android.app.ActivityManager am = (android.app.ActivityManager)
                    getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                am.moveTaskToFront(getTaskId(), 0);
                return;
            }
        } catch (Throwable t) {
            Log.i(TAG, "moveTaskToFront: " + t.getMessage());
        }
        try {
            Intent home = new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(home);
        } catch (Throwable t) {
            Log.i(TAG, "No se pudo volver al launcher: " + t.getMessage());
        }
    }

    private void openWazeStore() {
        try {
            Intent market = new Intent(Intent.ACTION_VIEW,
                    Uri.parse("market://details?id=com.waze"));
            market.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(market);
        } catch (Throwable t) {
            try {
                Intent web = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/apps/details?id=com.waze"));
                web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(web);
            } catch (Throwable t2) {
                Toast.makeText(this, "Abre la tienda de apps para instalar Waze",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    // ---------------------------------------------------------------- OBD

    private void autoConnectObd() {
        if (demoMode) return;
        if (!Prefs.obdAuto(this) || obdSuppressed) return;
        if (Prefs.obdAddress(this).length() == 0) return;
        if (!hasBtConnect()) return;
        if (obdState.connected || obdState.connecting) return;
        startObdService();
    }

    private void connectObd() {
        if (!hasBtConnect()) {
            startObdAfterPermission = true;
            requestBtPermissions();
            return;
        }
        String address = Prefs.obdAddress(this);
        if (address.length() == 0) {
            pickObdAfterPermission = true;
            showObdDevicePicker();
            return;
        }
        obdSuppressed = false;
        Prefs.setObdAuto(this, true);
        requestNotificationsIfNeeded();
        startObdService();
    }

    private void startObdService() {
        try {
            Intent i = new Intent(this, ObdService.class)
                    .setAction(ObdService.ACTION_CONNECT)
                    .putExtra(ObdService.EXTRA_ADDRESS, Prefs.obdAddress(this))
                    .putExtra(ObdService.EXTRA_NAME, Prefs.obdName(this))
                    .putExtra(ObdService.EXTRA_MODE, Prefs.obdMode(this));
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
        } catch (Throwable t) {
            Toast.makeText(this, "No se pudo iniciar OBD: " + t.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void disconnectObd() {
        obdSuppressed = true;
        Prefs.setObdAuto(this, false);
        startServiceAction(ObdService.ACTION_DISCONNECT);
    }

    private void startServiceAction(String action) {
        try {
            Intent i = new Intent(this, ObdService.class).setAction(action);
            startService(i);
        } catch (Throwable t) {
            Toast.makeText(this, "Servicio OBD no disponible", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean hasBtConnect() {
        if (Build.VERSION.SDK_INT < 31) return true;
        return checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasBtScan() {
        if (Build.VERSION.SDK_INT < 31) return true;
        return checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasBtPermissions() {
        return hasBtConnect() && hasBtScan();
    }

    private void requestBtPermissions() {
        if (Build.VERSION.SDK_INT < 31) return;
        requestPermissions(new String[]{
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
        }, REQ_BT);
    }

    private void requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQ_NOTIFICATIONS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_BT) {
            boolean connectGranted = hasBtConnect();
            boolean scanGranted = hasBtScan();
            boolean pick = pickObdAfterPermission;
            boolean start = startObdAfterPermission;
            boolean scan = scanAfterPermission;
            pickObdAfterPermission = false;
            startObdAfterPermission = false;
            scanAfterPermission = false;
            if (pick && connectGranted) {
                showObdDevicePicker();
            } else if (start && connectGranted) {
                connectObd();
            } else if (scan && scanGranted
                    && obdDeviceDialog != null && obdDeviceDialog.isShowing()) {
                startScan();
            }
            if (!connectGranted) {
                Toast.makeText(this, "Sin permiso Bluetooth no se puede conectar el VLinker",
                        Toast.LENGTH_LONG).show();
            } else if (scan && !scanGranted) {
                Toast.makeText(this, "Sin permiso de búsqueda no se pueden descubrir dispositivos",
                        Toast.LENGTH_LONG).show();
            }
            updateTopStatus();
            if (settingsDialog != null && settingsDialog.isShowing()
                    && settingsBody != null) {
                fillSettings(settingsBody);
            }
        } else if (requestCode == REQ_NOTIFICATIONS) {
            updateTopStatus();
            if (settingsDialog != null && settingsDialog.isShowing()
                    && settingsBody != null) {
                fillSettings(settingsBody);
            }
        }
    }

    private void showObdDevicePicker() {
        if (!hasBtConnect()) {
            pickObdAfterPermission = true;
            requestBtPermissions();
            return;
        }
        stopScan();
        final Dialog d = baseDialog();
        obdDeviceDialog = d;
        LinearLayout card = dialogCard(660);
        addDialogHeader(card, "VLINKER / OBD-II", "Elige el adaptador Bluetooth", d);

        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scanList = list;
        scanDevices = new LinkedHashMap<>();
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(list);
        int listHeight = Math.max(Ui.dp(this, 140),
                Math.min(Ui.dp(this, 270),
                        getResources().getDisplayMetrics().heightPixels - Ui.dp(this, 300)));
        card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, listHeight));

        populateBondedDevices(list);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        scanButton = actionButton("BUSCAR", true);
        scanButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (scanning) stopScan();
                else startScan();
            }
        });
        actions.addView(scanButton);
        TextView settings = actionButton("AJUSTES BLUETOOTH", false);
        settings.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                stopScan();
                d.dismiss();
                openBluetoothSettings();
            }
        });
        actions.addView(settings, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 8, 0, 0, 0, this));
        actions.addView(Ui.flexSpacer(this));
        TextView close = actionButton("CERRAR", false);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        actions.addView(close);
        card.addView(actions, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 12, 0, 0, this));

        TextView hint = Ui.text(this,
                "Enciende el VLinker. Si es Bluetooth clásico, vincúlalo primero en Ajustes Bluetooth.",
                8, Ui.MUTED, false);
        hint.setPadding(0, Ui.dp(this, 8), 0, 0);
        card.addView(hint);

        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface dialog) {
                stopScan();
                scanList = null;
                if (obdDeviceDialog == d) obdDeviceDialog = null;
            }
        });
        d.show();
    }

    private void populateBondedDevices(LinearLayout list) {
        if (list == null) return;
        try {
            BluetoothManager bm = (BluetoothManager)
                    getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = bm == null ? null : bm.getAdapter();
            if (adapter == null) {
                addDeviceHint(list, "Bluetooth no disponible en este equipo");
                return;
            }
            if (!adapter.isEnabled()) {
                addDeviceHint(list, "Activa Bluetooth para buscar el VLinker");
                return;
            }
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (bonded == null || bonded.isEmpty()) {
                addDeviceHint(list, "No hay dispositivos vinculados todavía");
                return;
            }
            List<BluetoothDevice> sorted = new ArrayList<>(bonded);
            Collections.sort(sorted, new Comparator<BluetoothDevice>() {
                @Override public int compare(BluetoothDevice a, BluetoothDevice b) {
                    int sa = isObdName(safeName(a)) ? 0 : 1;
                    int sb = isObdName(safeName(b)) ? 0 : 1;
                    if (sa != sb) return sa - sb;
                    return safeName(a).compareToIgnoreCase(safeName(b));
                }
            });
            for (BluetoothDevice device : sorted) {
                addDeviceRow(list, device.getAddress(), safeName(device), true);
            }
        } catch (Throwable t) {
            addDeviceHint(list, "No se pudo leer la lista: " + t.getMessage());
        }
    }

    private void addDeviceRow(LinearLayout list, final String address, final String name,
                              boolean bonded) {
        if (list == null) return;
        if (scanDevices != null && scanDevices.containsKey(address)) return;
        if (scanDevices != null) scanDevices.put(address, name);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 9),
                Ui.dp(this, 12), Ui.dp(this, 9));
        row.setBackground(Ui.ripple(this, Ui.rounded(this, 0x12FFFFFF, 12), 0x33FFFFFF));
        row.setLayoutParams(Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 0, 5, this));
        row.addView(Ui.icon(this, R.drawable.ic_bluetooth, 17,
                isObdName(name) ? Ui.ACCENT : Ui.DIM));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(Ui.dp(this, 10), 0, 0, 0);
        TextView label = Ui.text(this, name.length() > 0 ? name : "Dispositivo", 11,
                Ui.TEXT, true);
        TextView sub = Ui.text(this, address, 8, Ui.MUTED, false);
        texts.addView(label);
        texts.addView(sub);
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (bonded) {
            TextView chip = Ui.chip(this, "VINCULADO", Ui.DIM, 0x1AFFFFFF, 20);
            row.addView(chip);
        }
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Prefs.setObdDevice(MainActivity.this, address, name);
                stopScan();
                if (obdDeviceDialog != null) obdDeviceDialog.dismiss();
                Toast.makeText(MainActivity.this,
                        "VLinker guardado. Conectando…", Toast.LENGTH_SHORT).show();
                connectObd();
            }
        });
        list.addView(row);
    }

    private void addDeviceHint(LinearLayout list, String text) {
        TextView t = Ui.text(this, text, 9, Ui.DIM, false);
        t.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), 0, Ui.dp(this, 6));
        list.addView(t);
    }

    private boolean isObdName(String name) {
        if (name == null) return false;
        String s = name.toLowerCase(Locale.ROOT);
        return s.contains("vlink") || s.contains("v-link") || s.contains("vgate")
                || s.contains("obd") || s.contains("elm") || s.contains("327");
    }

    private String safeName(BluetoothDevice device) {
        try {
            String n = device.getName();
            return n == null ? "" : n;
        } catch (Throwable t) {
            return "";
        }
    }

    private void startScan() {
        if (scanning) return;
        if (!hasBtScan()) {
            scanAfterPermission = true;
            requestBtPermissions();
            return;
        }
        BluetoothManager bm = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = bm == null ? null : bm.getAdapter();
        if (adapter == null || !adapter.isEnabled()) {
            openBluetoothSettings();
            return;
        }
        scanning = true;
        if (scanButton != null) scanButton.setText("BUSCANDO…");
        addDeviceHint(scanList, "Buscando dispositivos…");

        try {
            bleScanner = adapter.getBluetoothLeScanner();
            scanCallback = new ScanCallback() {
                @Override public void onScanResult(int callbackType, ScanResult result) {
                    if (result == null) return;
                    BluetoothDevice device = result.getDevice();
                    if (device == null) return;
                    String name = "";
                    try {
                        name = device.getName();
                    } catch (Throwable ignored) {
                    }
                    if ((name == null || name.length() == 0) && result.getScanRecord() != null) {
                        name = result.getScanRecord().getDeviceName();
                    }
                    addDeviceRow(scanList, device.getAddress(), name == null ? "" : name, false);
                }

                @Override public void onBatchScanResults(List<ScanResult> results) {
                    if (results == null) return;
                    for (ScanResult r : results) onScanResult(0, r);
                }
            };
            if (bleScanner != null) bleScanner.startScan(scanCallback);
        } catch (Throwable t) {
            Log.i(TAG, "BLE scan: " + t.getMessage());
        }

        try {
            discoveryReceiver = new BroadcastReceiver() {
                @Override public void onReceive(Context context, Intent intent) {
                    if (BluetoothDevice.ACTION_FOUND.equals(intent.getAction())) {
                        BluetoothDevice device = intent.getParcelableExtra(
                                BluetoothDevice.EXTRA_DEVICE);
                        if (device == null) return;
                        String name = intent.getStringExtra(BluetoothDevice.EXTRA_NAME);
                        if (name == null) name = safeName(device);
                        addDeviceRow(scanList, device.getAddress(), name, false);
                    }
                }
            };
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(discoveryReceiver,
                        new IntentFilter(BluetoothDevice.ACTION_FOUND),
                        Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(discoveryReceiver,
                        new IntentFilter(BluetoothDevice.ACTION_FOUND));
            }
            adapter.startDiscovery();
        } catch (Throwable t) {
            Log.i(TAG, "discovery: " + t.getMessage());
        }

        handler.postDelayed(new Runnable() {
            @Override public void run() { stopScan(); }
        }, 10000L);
    }

    private void stopScan() {
        scanning = false;
        if (scanButton != null) scanButton.setText("BUSCAR");
        try {
            if (bleScanner != null && scanCallback != null) {
                bleScanner.stopScan(scanCallback);
            }
        } catch (Throwable ignored) {
        }
        bleScanner = null;
        scanCallback = null;
        try {
            BluetoothManager bm = (BluetoothManager)
                    getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = bm == null ? null : bm.getAdapter();
            if (adapter != null && adapter.isDiscovering()) adapter.cancelDiscovery();
        } catch (Throwable ignored) {
        }
        if (discoveryReceiver != null) {
            try {
                unregisterReceiver(discoveryReceiver);
            } catch (Throwable ignored) {
            }
            discoveryReceiver = null;
        }
    }

    // ---------------------------------------------------------------- ajustes

    private void showSettings() {
        dismissDialog(settingsDialog);
        final Dialog d = baseDialog();
        settingsDialog = d;

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(this, 24), Ui.dp(this, 18),
                Ui.dp(this, 24), Ui.dp(this, 22));
        card.setBackground(Ui.gradient(this,
                new int[]{0xF20D1620, 0xFA080C11},
                GradientDrawable.Orientation.TOP_BOTTOM, 20));
        scroll.addView(card);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(this, "AJUSTES", 21, Ui.TEXT, true);
        title.setLetterSpacing(0.08f);
        header.addView(title);
        header.addView(Ui.flexSpacer(this));
        header.addView(circleButton(R.drawable.ic_close, 36, 0x1FFFFFFF, Ui.TEXT,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { d.dismiss(); }
                }));
        card.addView(header);

        settingsBody = new LinearLayout(this);
        settingsBody.setOrientation(LinearLayout.VERTICAL);
        card.addView(settingsBody, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        fillSettings(settingsBody);

        int width = Math.min(Ui.dp(this, 860),
                getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 64));
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(
                width, ViewGroup.LayoutParams.MATCH_PARENT);
        slp.gravity = Gravity.CENTER;
        FrameLayout content = dialogContent(d);
        if (content != null) content.addView(scroll, slp);

        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface dialog) {
                if (settingsDialog == d) {
                    settingsDialog = null;
                    settingsBody = null;
                }
            }
        });
        d.show();
    }

    private void fillSettings(LinearLayout body) {
        if (body == null) return;
        body.removeAllViews();
        body.addView(section("RADIO NATIVA"));

        String radioPkg = Prefs.radioPkg(this);
        String radioName = labelForPackage(radioPkg);
        body.addView(settingRow("App de radio",
                radioPkg.length() == 0
                        ? (HcnRadio.isAvailable(this)
                            ? "Automática · HCN Hengchen detectada"
                            : "Detección automática")
                        : radioName + " · " + radioPkg,
                action("ELEGIR", new View.OnClickListener() {
                    @Override public void onClick(View v) { showRadioPicker(); }
                })));

        String mode = radioModeLabel(Prefs.radioMode(this));
        body.addView(settingRow("Modo de control", mode,
                action("CAMBIAR", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Prefs.setRadioMode(MainActivity.this,
                                (Prefs.radioMode(MainActivity.this) + 1) % 3);
                        fillSettings(settingsBody);
                        Toast.makeText(MainActivity.this,
                                radioModeLabel(Prefs.radioMode(MainActivity.this)),
                                Toast.LENGTH_SHORT).show();
                    }
                })));

        body.addView(settingRow("Radio del sistema",
                radio == null ? "—" : radio.hcnDiagnostic(),
                action("ACTUALIZAR", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (radio != null) radio.refresh();
                        Toast.makeText(MainActivity.this, "Releyendo la radio…",
                                Toast.LENGTH_SHORT).show();
                        fillSettings(settingsBody);
                    }
                })));

        LinearLayout testRow = new LinearLayout(this);
        testRow.setOrientation(LinearLayout.HORIZONTAL);
        testRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView test = action("◀  PROBAR", false);
        test.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (radio != null) radio.previous();
                Toast.makeText(MainActivity.this, "Anterior enviado",
                        Toast.LENGTH_SHORT).show();
            }
        });
        testRow.addView(test);
        TextView test2 = action("PROBAR  ▶", true);
        test2.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (radio != null) radio.next();
                Toast.makeText(MainActivity.this, "Siguiente enviado",
                        Toast.LENGTH_SHORT).show();
            }
        });
        testRow.addView(test2, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 7, 0, 0, 0, this));
        testRow.addView(Ui.flexSpacer(this));
        TextView openRadio = action("ABRIR RADIO", false);
        openRadio.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (radio != null) radio.openRadio();
            }
        });
        testRow.addView(openRadio);
        body.addView(testRow, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 7, 0, 0, this));

        body.addView(section("OBD-II / VLINKER"));
        String obdName = Prefs.obdName(this);
        String obdAddress = Prefs.obdAddress(this);
        body.addView(settingRow("Adaptador",
                obdAddress.length() == 0 ? "Sin dispositivo"
                        : (obdName.length() > 0 ? obdName : obdAddress)
                          + " · " + obdAddress,
                action("ELEGIR", new View.OnClickListener() {
                    @Override public void onClick(View v) { showObdDevicePicker(); }
                })));

        body.addView(settingRow("Conexión",
                obdModeLabel(Prefs.obdMode(this)) + " · "
                        + (Prefs.obdAuto(this) ? "auto al iniciar" : "manual"),
                action("CAMBIAR", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Prefs.setObdMode(MainActivity.this,
                                (Prefs.obdMode(MainActivity.this) + 1) % 3);
                        fillSettings(settingsBody);
                    }
                })));

        body.addView(settingRow("Conectar al iniciar",
                "Reconecta el VLinker cuando arranca el launcher",
                action(Prefs.obdAuto(this) ? "SÍ" : "NO", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Prefs.setObdAuto(MainActivity.this, !Prefs.obdAuto(MainActivity.this));
                        fillSettings(settingsBody);
                    }
                })));

        LinearLayout obdButtons = new LinearLayout(this);
        obdButtons.setOrientation(LinearLayout.HORIZONTAL);
        obdButtons.setGravity(Gravity.CENTER_VERTICAL);
        boolean active = obdState.connected || obdState.connecting;
        TextView connect = action(active ? "DESCONECTAR" : "CONECTAR", !active);
        connect.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (obdState.connected || obdState.connecting) disconnectObd();
                else connectObd();
                fillSettings(settingsBody);
            }
        });
        obdButtons.addView(connect);
        TextView read = action("LEER DTC", false);
        read.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (obdState.connected) {
                    startServiceAction(ObdService.ACTION_DTC_READ);
                    Toast.makeText(MainActivity.this, "Leyendo DTC…",
                            Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(MainActivity.this, "Conecta el VLinker primero",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });
        obdButtons.addView(read, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 7, 0, 0, 0, this));
        TextView clear = action("BORRAR DTC", false);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (obdState.connected) {
                    startServiceAction(ObdService.ACTION_DTC_CLEAR);
                    Toast.makeText(MainActivity.this, "Borrando DTC…",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });
        obdButtons.addView(clear, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 7, 0, 0, 0, this));
        obdButtons.addView(Ui.flexSpacer(this));
        TextView status = Ui.text(this,
                obdState.connected ? "● Conectado"
                        : obdState.connecting ? "● Conectando…" : "● Desconectado",
                9, obdState.connected ? Ui.GREEN : obdState.connecting ? Ui.AMBER : Ui.DIM,
                true);
        obdButtons.addView(status);
        body.addView(obdButtons, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 7, 0, 0, this));

        body.addView(section("WAZE"));
        body.addView(settingRow("Acceso a notificaciones",
                NotificationStore.isListenerEnabled(this)
                        ? "Activo · ruta y radio" : "Necesario para leer la ruta de Waze",
                action(NotificationStore.isListenerEnabled(this) ? "OK" : "ACTIVAR",
                        new View.OnClickListener() {
                            @Override public void onClick(View v) { openNotificationAccess(); }
                        })));
        body.addView(settingRow("Volver al launcher",
                "Waze sigue en segundo plano tras abrirlo ("
                        + String.format(Locale.getDefault(), "%.1f",
                          Prefs.wazeBackgroundDelay(this) / 1000f) + " s)",
                action("CAMBIAR", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        int current = Prefs.wazeBackgroundDelay(MainActivity.this);
                        int next = current <= 2500 ? 4000 : current <= 4000 ? 6000 : 2500;
                        Prefs.setWazeBackgroundDelay(MainActivity.this, next);
                        fillSettings(settingsBody);
                    }
                })));
        LinearLayout wazeButtons = new LinearLayout(this);
        wazeButtons.setOrientation(LinearLayout.HORIZONTAL);
        wazeButtons.setGravity(Gravity.CENTER_VERTICAL);
        TextView openWaze = action("ABRIR WAZE", false);
        openWaze.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { launchWaze(false); }
        });
        wazeButtons.addView(openWaze);
        TextView bg = action("PROBAR 2º PLANO", true);
        bg.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { launchWaze(true); }
        });
        wazeButtons.addView(bg, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 7, 0, 0, 0, this));
        body.addView(wazeButtons, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 7, 0, 0, this));

        body.addView(section("PERMISOS Y SISTEMA"));
        body.addView(settingRow("Acceso a notificaciones",
                NotificationStore.isListenerEnabled(this) ? "Concedido" : "Sin conceder",
                action(NotificationStore.isListenerEnabled(this) ? "OK" : "ABRIR",
                        new View.OnClickListener() {
                            @Override public void onClick(View v) { openNotificationAccess(); }
                        })));
        body.addView(settingRow("Acceso de uso",
                hasUsageAccess() ? "Concedido · apps recientes" : "Opcional · apps recientes",
                action(hasUsageAccess() ? "OK" : "ABRIR", new View.OnClickListener() {
                    @Override public void onClick(View v) { openUsageAccess(); }
                })));
        body.addView(settingRow("Bluetooth",
                hasBtPermissions() ? "Concedido" : "Necesario para el VLinker",
                action(hasBtPermissions() ? "OK" : "CONCEDER", new View.OnClickListener() {
                    @Override public void onClick(View v) { requestBtPermissions(); }
                })));
        if (Build.VERSION.SDK_INT >= 33) {
            boolean notif = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
            body.addView(settingRow("Notificaciones",
                    notif ? "Concedidas" : "Para el aviso del OBD",
                    action(notif ? "OK" : "CONCEDER", new View.OnClickListener() {
                        @Override public void onClick(View v) { requestNotificationsIfNeeded(); }
                    })));
        }

        body.addView(section("ACERCA DE"));
        body.addView(settingRow("Hernandez Launcher",
                "v1.0.0 · " + getPackageName()
                        + "\nLa tarjeta Waze refleja la notificación de navegación; no dibuja teselas.",
                null));
        body.addView(settingRow("Repositorio",
                "hernan840308/HernandezLauncher · mejoras del repo origen",
                action("COPIAR", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                                getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(android.content.ClipData.newPlainText(
                                    "repo", "https://github.com/hernan840308/HernandezLauncher"));
                            Toast.makeText(MainActivity.this, "Repositorio copiado",
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                })));
    }

    private LinearLayout section(String title) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.label(this, title, 8, Ui.ACCENT);
        t.setPadding(Ui.dp(this, 3), Ui.dp(this, 16),
                Ui.dp(this, 3), Ui.dp(this, 5));
        box.addView(t);
        return box;
    }

    private View settingRow(String title, String subtitle, View right) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 13), Ui.dp(this, 9),
                Ui.dp(this, 11), Ui.dp(this, 9));
        row.setBackground(Ui.rounded(this, 0x10FFFFFF, 12));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(this, title, 11, Ui.TEXT, true);
        TextView s = Ui.text(this, subtitle == null ? "" : subtitle, 8, Ui.DIM, false);
        s.setPadding(0, Ui.dp(this, 1), 0, 0);
        s.setMaxLines(2);
        s.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(t);
        texts.addView(s);
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (right != null) row.addView(right);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(row);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, Ui.dp(this, 4));
        wrap.setLayoutParams(lp);
        return wrap;
    }

    private TextView action(String text, View.OnClickListener listener) {
        TextView t = Ui.text(this, text, 8, Ui.ACCENT, true);
        t.setLetterSpacing(0.05f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(this, 11), Ui.dp(this, 6),
                Ui.dp(this, 11), Ui.dp(this, 6));
        t.setBackground(Ui.ripple(this, Ui.rounded(this, 0x1F38BDF8, 14), 0x33FFFFFF));
        if (listener != null) {
            t.setOnClickListener(listener);
            Ui.focusScale(t);
            Ui.pressScale(t);
        }
        return t;
    }

    private TextView action(String text, boolean accent) {
        TextView t = action(text, (View.OnClickListener) null);
        if (accent) {
            t.setTextColor(Ui.ON_ACCENT);
            t.setBackground(Ui.ripple(this, Ui.rounded(this, Ui.ACCENT, 14), 0x5504121A));
        }
        Ui.focusScale(t);
        Ui.pressScale(t);
        return t;
    }

    private String radioModeLabel(int mode) {
        if (mode == Prefs.RADIO_MODE_MEDIA) return "Teclas multimedia";
        if (mode == Prefs.RADIO_MODE_NOTIFICATION) return "Solo notificación";
        return "Automático (recomendado)";
    }

    private String obdModeLabel(int mode) {
        if (mode == Prefs.OBD_MODE_CLASSIC) return "Bluetooth clásico";
        if (mode == Prefs.OBD_MODE_BLE) return "BLE";
        return "Automático";
    }

    private String labelForPackage(String pkg) {
        AppEntry a = findApp(pkg);
        return a == null ? "App" : a.label;
    }

    private void showRadioPicker() {
        final Dialog d = baseDialog();
        LinearLayout card = dialogCard(700);
        addDialogHeader(card, "RADIO NATIVA", "La app que controla la tarjeta", d);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        int listHeight = Math.max(Ui.dp(this, 160),
                Math.min(Ui.dp(this, 360),
                        getResources().getDisplayMetrics().heightPixels - Ui.dp(this, 240)));
        card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, listHeight));

        String current = Prefs.radioPkg(this);
        addChoice(list, "Detección automática",
                "Busca la radio por notificación o MediaSession", null, current.length() == 0,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Prefs.setRadio(MainActivity.this, "", "");
                        if (radio != null) radio.setConfiguredPackage("");
                        d.dismiss();
                        fillSettings(settingsBody);
                        updateRadioCard();
                    }
                });

        Set<String> added = new HashSet<>();
        TextView detected = Ui.label(this, "DETECTADAS", 8, Ui.DIM);
        detected.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 3));
        list.addView(detected);
        for (AppEntry a : apps) {
            if (!RadioMeta.looksLikeRadio(a.pkg, a.label)) continue;
            if (!added.add(a.pkg)) continue;
            addChoice(list, a.label, a.pkg, a.icon, a.pkg.equals(current),
                    pickRadioListener(d, a));
        }

        TextView all = Ui.label(this, "TODAS LAS APPS", 8, Ui.DIM);
        all.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 3));
        list.addView(all);
        for (AppEntry a : apps) {
            if (!added.add(a.pkg)) continue;
            addChoice(list, a.label, a.pkg, a.icon, a.pkg.equals(current),
                    pickRadioListener(d, a));
        }

        d.show();
    }

    private View.OnClickListener pickRadioListener(final Dialog d, final AppEntry a) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) {
                Prefs.setRadio(MainActivity.this, a.pkg, a.component);
                if (radio != null) radio.setConfiguredPackage(a.pkg);
                d.dismiss();
                fillSettings(settingsBody);
                updateRadioCard();
                Toast.makeText(MainActivity.this, "Radio: " + a.label,
                        Toast.LENGTH_SHORT).show();
            }
        };
    }

    private void addChoice(LinearLayout list, String title, String subtitle, Bitmap icon,
                           boolean selected, View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 8),
                Ui.dp(this, 12), Ui.dp(this, 8));
        row.setBackground(Ui.ripple(this, Ui.rounded(this, 0x10FFFFFF, 12), 0x33FFFFFF));
        if (icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(icon);
            row.addView(iv, new LinearLayout.LayoutParams(
                    Ui.dp(this, 30), Ui.dp(this, 30)));
        } else {
            row.addView(Ui.icon(this, R.drawable.ic_radio, 22, Ui.ACCENT),
                    new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30)));
        }
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(Ui.dp(this, 10), 0, 0, 0);
        TextView t = Ui.text(this, title, 11, Ui.TEXT, true);
        TextView s = Ui.text(this, subtitle, 8, Ui.MUTED, false);
        s.setSingleLine(true);
        s.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(t);
        texts.addView(s);
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (selected) {
            row.addView(Ui.chip(this, "ACTIVA", Ui.ON_ACCENT, Ui.ACCENT, 20));
        }
        row.setOnClickListener(listener);
        Ui.focusScale(row);
        Ui.pressScale(row);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, Ui.dp(this, 4));
        list.addView(row, lp);
    }

    // ---------------------------------------------------------------- permisos

    private void showPermissionsDialog() {
        final Dialog d = baseDialog();
        LinearLayout card = dialogCard(680);
        addDialogHeader(card, "PERMISOS", "Para que todo funcione en el coche", d);

        addPermissionRow(card, "Acceso a notificaciones",
                "Ruta de Waze y emisora/botones de la radio",
                NotificationStore.isListenerEnabled(this),
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        d.dismiss();
                        openNotificationAccess();
                    }
                });
        addPermissionRow(card, "Acceso de uso",
                "Ordena las apps por uso reciente",
                hasUsageAccess(),
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        d.dismiss();
                        openUsageAccess();
                    }
                });
        addPermissionRow(card, "Bluetooth",
                "Conexión con el VLinker OBD-II",
                hasBtPermissions(),
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        d.dismiss();
                        if (Build.VERSION.SDK_INT >= 31) requestBtPermissions();
                        else openBluetoothSettings();
                    }
                });
        if (Build.VERSION.SDK_INT >= 33) {
            addPermissionRow(card, "Notificaciones",
                    "Aviso del servicio OBD en segundo plano",
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                            == PackageManager.PERMISSION_GRANTED,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            requestNotificationsIfNeeded();
                        }
                    });
        }

        TextView hint = Ui.text(this,
                "El acceso a notificaciones se activa en Ajustes del sistema → Acceso a notificaciones → Hernandez Launcher.",
                8, Ui.MUTED, false);
        hint.setPadding(0, Ui.dp(this, 10), 0, 0);
        card.addView(hint);

        TextView close = action("CERRAR", new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        LinearLayout footer = new LinearLayout(this);
        footer.setGravity(Gravity.END);
        footer.addView(close);
        card.addView(footer, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 12, 0, 0, this));
        d.show();
    }

    private void addPermissionRow(LinearLayout card, String title, String subtitle,
                                  boolean granted, View.OnClickListener open) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 13), Ui.dp(this, 9),
                Ui.dp(this, 11), Ui.dp(this, 9));
        row.setBackground(Ui.rounded(this, 0x10FFFFFF, 12));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(this, title, 11, Ui.TEXT, true);
        TextView s = Ui.text(this, subtitle, 8, Ui.DIM, false);
        texts.addView(t);
        texts.addView(s);
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(Ui.chip(this, granted ? "LISTO" : "FALTA",
                granted ? Ui.GREEN : Ui.AMBER,
                granted ? 0x2234D399 : 0x22F59E0B, 20));
        TextView b = action(granted ? "OK" : "ACTIVAR", open);
        row.addView(b, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 8, 0, 0, 0, this));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, Ui.dp(this, 5));
        card.addView(row, lp);
    }

    private boolean hasUsageAccess() {
        try {
            AppOpsManager ops = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
            if (ops == null) return false;
            int mode;
            if (Build.VERSION.SDK_INT >= 29) {
                mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(), getPackageName());
            } else {
                mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(), getPackageName());
            }
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) {
            return false;
        }
    }

    private void openNotificationAccess() {
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable t2) {
                openAppSettings();
            }
        }
    }

    private void openUsageAccess() {
        try {
            startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            openAppSettings();
        }
    }

    private void openBluetoothSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            openAppSettings();
        }
    }

    private void openAppSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName()))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable ignored) {
        }
    }

    private void maybeShowWelcome() {
        if (demoMode) return;
        if (Prefs.setupSeen(this)) return;
        Prefs.setSetupSeen(this);
        if (NotificationStore.isListenerEnabled(this)) return;
        final Dialog d = baseDialog();
        LinearLayout card = dialogCard(660);
        TextView title = Ui.text(this, "BIENVENIDO", 21, Ui.TEXT, true);
        title.setLetterSpacing(0.08f);
        card.addView(title);
        TextView body = Ui.text(this,
                "Hernandez Launcher ya está listo para tu pantalla de 9\".\n\n"
                + "• Activa el acceso a notificaciones para leer la ruta de Waze y controlar la radio nativa.\n"
                + "• Vincula tu VLinker OBD-II por Bluetooth para ver velocidad, RPM y temperatura.\n"
                + "• Waze puede seguir navegando mientras el launcher muestra la radio y el OBD.",
                11, Ui.DIM, false);
        body.setLineSpacing(Ui.dp(this, 2), 1f);
        body.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 4));
        card.addView(body);
        LinearLayout buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.END);
        TextView later = action("AHORA NO", new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        buttons.addView(later);
        TextView setup = action("CONFIGURAR", new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                showPermissionsDialog();
            }
        });
        buttons.addView(setup, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 8, 0, 0, 0, this));
        card.addView(buttons, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0, 12, 0, 0, this));
        attachCard(d, card);
        d.show();
    }

    // ---------------------------------------------------------------- diálogos base

    private Dialog baseDialog() {
        Dialog d = new Dialog(this, R.style.DialogTheme);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout scrim = new FrameLayout(this);
        scrim.setBackgroundColor(0xF2080C11);
        d.setContentView(scrim);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false);
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsetsController c = w.getInsetsController();
                if (c != null) {
                    c.hide(WindowInsets.Type.systemBars());
                    c.setSystemBarsBehavior(
                            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            }
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
        d.setCanceledOnTouchOutside(false);
        return d;
    }

    private FrameLayout dialogContent(Dialog d) {
        try {
            Window w = d.getWindow();
            if (w == null) return null;
            View v = w.getDecorView().findViewById(android.R.id.content);
            if (v instanceof FrameLayout) return (FrameLayout) v;
        } catch (Throwable ignored) {
        }
        return null;
    }

    private void attachCard(Dialog d, LinearLayout card) {
        FrameLayout content = dialogContent(d);
        if (content == null || card.getParent() != null) return;
        int max = card.getTag() instanceof Integer ? (Integer) card.getTag() : 700;
        int width = Math.min(Ui.dp(this, max),
                getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 48));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                width, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER;
        content.addView(card, lp);
    }

    private LinearLayout dialogCard(int maxWidthDp) {
        // El contenedor real se agrega en show()/showSettings()/etc.
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(this, 22), Ui.dp(this, 16),
                Ui.dp(this, 22), Ui.dp(this, 18));
        card.setBackground(Ui.gradient(this,
                new int[]{0xF20D1620, 0xFA080C11},
                GradientDrawable.Orientation.TOP_BOTTOM, 20));
        card.setTag(maxWidthDp);
        return card;
    }

    private void addDialogHeader(LinearLayout card, String title, String subtitle,
                                 final Dialog d) {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(this, title, 18, Ui.TEXT, true);
        t.setLetterSpacing(0.08f);
        TextView s = Ui.text(this, subtitle, 9, Ui.DIM, false);
        texts.addView(t);
        texts.addView(s);
        header.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(circleButton(R.drawable.ic_close, 34, 0x1FFFFFFF, Ui.TEXT,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { d.dismiss(); }
                }));
        card.addView(header);
        attachCard(d, card);
    }

    private void dismissDialog(Dialog d) {
        try {
            if (d != null && d.isShowing()) d.dismiss();
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------------- modo demo

    /** Solo para capturas y pruebas visuales: se activa con el extra "demo". */
    private void applyDemo() {
        RadioState r = new RadioState();
        r.station = "La Mega";
        r.detail = "RDS · Bogotá · 99.9";
        r.band = "FM";
        r.pkg = "com.demo.radio";
        r.source = "FM";
        r.frequency = 99.9;
        r.playing = true;
        r.available = true;
        r.online = false;
        r.updatedAt = System.currentTimeMillis();
        radioState = r;

        ObdState o = new ObdState();
        o.connected = true;
        o.status = "Leyendo datos";
        o.deviceName = "VLinker MC+";
        o.protocol = "CAN 11/500";
        o.speed = 62;
        o.rpm = 2450;
        o.coolant = 88;
        o.voltage = 13.8;
        o.throttle = 23;
        o.intake = 31;
        o.dtcCount = 0;
        o.updatedAt = System.currentTimeMillis();
        obdState = o;

        NotificationStore.Snapshot w = new NotificationStore.Snapshot();
        w.pkg = "com.waze";
        w.id = 77;
        w.title = "Gira a la derecha en Calle 26";
        w.text = "1.2 km";
        w.subText = "18:42 ETA";
        w.category = "navigation";
        w.ongoing = true;
        w.capturedAt = System.currentTimeMillis();
        demoWaze = w;

        updateRadioCard();
        updateObdCard();
        updateNavCard();
        updateTopStatus();
    }

    // ---------------------------------------------------------------- modelos

    private static final class AppEntry {
        final String pkg;
        final String label;
        final Bitmap icon;
        final Intent launch;
        final boolean system;
        final String component;

        AppEntry(String pkg, String label, Bitmap icon, Intent launch,
                 boolean system, String component) {
            this.pkg = pkg;
            this.label = label;
            this.icon = icon;
            this.launch = launch;
            this.system = system;
            this.component = component;
        }
    }
}
