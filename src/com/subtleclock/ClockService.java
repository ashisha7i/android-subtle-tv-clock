package com.subtleclock;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import java.util.Date;

/**
 * Draws a tiny, non-interactive clock on top of everything, and hosts the phone
 * settings page. The service keeps running while the clock is hidden, so the
 * phone page and remote shortcut can always bring it back.
 */
public class ClockService extends Service {
    private static final String CHANNEL = "clock";
    private WindowManager wm;
    private TextView clock;
    private WindowManager.LayoutParams lp;
    private WebServer web;
    private int baseX, baseY, tick;

    private final BroadcastReceiver timeReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { update(); }
    };

    /** Any settings change (TV screen, phone page, remote shortcut) is applied live. */
    private final SharedPreferences.OnSharedPreferenceChangeListener prefsChanged =
            new SharedPreferences.OnSharedPreferenceChangeListener() {
                @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) {
                    if ("phone".equals(key)) syncWebServer();
                    else restyle();
                }
            };

    static void start(Context c) {
        if (!Settings.canDrawOverlays(c)) return;
        Intent i = new Intent(c, ClockService.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    /** Flip the clock on/off (used by the remote shortcut, the tile and the settings screen). */
    static void toggle(Context c) {
        Prefs.setEnabled(c, !Prefs.enabled(c));
        start(c);   // make sure the service is running; it picks up the change itself
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        goForeground();
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return; }

        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        clock = new TextView(this);
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        clock.setShadowLayer(4f, 0f, 1f, Color.argb(160, 0, 0, 0)); // readable on bright scenes
        clock.setIncludeFontPadding(false);

        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE      // never steals the remote
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        applyStyle();
        wm.addView(clock, lp);

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(timeReceiver, f);
        Prefs.listen(this, prefsChanged);
        syncWebServer();
        update();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        restyle();
        return START_STICKY;
    }

    private void restyle() {
        if (clock == null) return;
        applyStyle();
        update();
    }

    private void syncWebServer() {
        if (Prefs.phone(this)) {
            if (web == null) { web = new WebServer(getApplicationContext()); web.start(); }
        } else if (web != null) {
            web.stop();
            web = null;
        }
    }

    private void applyStyle() {
        int corner = Prefs.corner(this);
        int sizeSp = Prefs.SIZES_SP[Prefs.size(this)];
        int alpha = Prefs.OPACITY_PCT[Prefs.opacity(this)] * 255 / 100;
        clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        clock.setTextColor(Color.argb(alpha, 255, 255, 255));
        clock.setVisibility(Prefs.enabled(this) ? View.VISIBLE : View.GONE);

        int g;
        switch (corner) {
            case 1:  g = Gravity.TOP | Gravity.LEFT; break;
            case 2:  g = Gravity.BOTTOM | Gravity.RIGHT; break;
            case 3:  g = Gravity.BOTTOM | Gravity.LEFT; break;
            default: g = Gravity.TOP | Gravity.RIGHT;
        }
        lp.gravity = g;
        // Keep inside the TV-safe area (~3-5% overscan margin).
        float d = getResources().getDisplayMetrics().density;
        baseX = Math.round(32 * d);
        baseY = Math.round(20 * d);
    }

    private void update() {
        if (clock == null) return;
        clock.setText(DateFormat.getTimeFormat(this).format(new Date()));
        // Drift a few pixels each minute so nothing burns into the panel.
        tick++;
        float d = getResources().getDisplayMetrics().density;
        int[] dx = {0, 2, 4, 2, 0, -2, -4, -2};
        int[] dy = {0, 1, 2, 3, 4, 3, 2, 1};
        lp.x = baseX + Math.round(dx[tick % 8] * d);
        lp.y = baseY + Math.round(dy[tick % 8] * d);
        try { wm.updateViewLayout(clock, lp); } catch (IllegalArgumentException ignored) {}
    }

    private void goForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Clock overlay", NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.icon)
                .setContentTitle("Subtle Clock is running")
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
    }

    @Override
    public void onDestroy() {
        Prefs.unlisten(this, prefsChanged);
        if (web != null) { web.stop(); web = null; }
        if (clock != null) {
            try { unregisterReceiver(timeReceiver); } catch (IllegalArgumentException ignored) {}
            try { wm.removeView(clock); } catch (IllegalArgumentException ignored) {}
            clock = null;
        }
        super.onDestroy();
    }
}
