package com.subtleclock;

import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Date;

/**
 * Draws a tiny, non-interactive clock on top of everything. When the alarm goes off the
 * clock grows, pulses amber and shows the optional message, even if it was hidden.
 */
public class ClockService extends Service {
    private static final String CHANNEL = "clock";
    private static final String ACTION_RING = "com.subtleclock.RING";
    private static final long RING_MS = 5 * 60 * 1000;   // gives up if nobody stops it
    private static final int AMBER = Color.rgb(255, 179, 0);

    /** The running service, if any. Everything here happens on the main thread. */
    private static ClockService running;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private LinearLayout face;          // what is on screen: time, with the alarm message below
    private TextView clock, message;
    private ValueAnimator pulse;        // non-null while the alarm is going off
    private WindowManager.LayoutParams lp;
    private int baseX, baseY, tick;

    private final BroadcastReceiver timeReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { update(); }
    };

    private final Runnable ringTimeout = new Runnable() {
        @Override public void run() { stopRinging(); }
    };

    static void start(Context c) {
        if (!Settings.canDrawOverlays(c) || !Prefs.enabled(c)) return;
        Intent i = new Intent(c, ClockService.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    static void stop(Context c) {
        if (isRinging()) return;        // hiding the clock doesn't cancel an alarm; it closes afterwards
        c.stopService(new Intent(c, ClockService.class));
    }

    static boolean isRinging() { return running != null && running.pulse != null; }

    /** Show the alarm on the clock face now. */
    static void ring(Context c) {
        if (!Settings.canDrawOverlays(c)) return;
        c.startForegroundService(new Intent(c, ClockService.class).setAction(ACTION_RING));
    }

    /** Remote shortcut and "Clock on/off" tile: stop an active alarm (returns true), else show/hide. */
    static boolean shortcut(Context c) {
        if (isRinging()) { running.stopRinging(); return true; }
        toggle(c);
        return false;
    }

    /** Flip the clock on/off. */
    static void toggle(Context c) {
        boolean on = !Prefs.enabled(c);
        Prefs.setEnabled(c, on);
        if (on) start(c); else stop(c);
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
        message = new TextView(this);
        message.setShadowLayer(4f, 0f, 1f, Color.argb(160, 0, 0, 0));
        message.setTextColor(Color.WHITE);
        message.setMaxLines(3);
        message.setEllipsize(TextUtils.TruncateAt.END);
        message.setMaxWidth(dp(280));
        face = new LinearLayout(this);
        face.setOrientation(LinearLayout.VERTICAL);
        face.addView(clock, new LinearLayout.LayoutParams(-2, -2));
        face.addView(message, new LinearLayout.LayoutParams(-2, -2));

        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE      // never steals the remote
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        applyStyle();
        wm.addView(face, lp);
        running = this;

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(timeReceiver, f);
        update();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (face == null) return START_NOT_STICKY;
        if (intent != null && ACTION_RING.equals(intent.getAction())) startRinging();
        if (pulse == null && !Prefs.enabled(this)) { stopSelf(); return START_NOT_STICKY; }
        applyStyle();
        update();
        return START_STICKY;
    }

    private void startRinging() {
        Log.d("SubtleClock", "Alarm on");
        handler.removeCallbacks(ringTimeout);
        handler.postDelayed(ringTimeout, RING_MS);
        if (pulse != null) return;

        final GradientDrawable pill = new GradientDrawable();
        pill.setColor(Color.argb(190, 0, 0, 0));
        pill.setCornerRadius(dp(14));
        face.setBackground(pill);
        face.setPadding(dp(16), dp(10), dp(16), dp(10));

        pulse = ValueAnimator.ofArgb(AMBER, Color.WHITE);
        pulse.setDuration(800);
        pulse.setRepeatMode(ValueAnimator.REVERSE);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                int color = (Integer) a.getAnimatedValue();
                clock.setTextColor(color);
                pill.setStroke(dp(2), color);
            }
        });
        pulse.start();
    }

    private void stopRinging() {
        if (pulse == null) return;
        Log.d("SubtleClock", "Alarm off");
        handler.removeCallbacks(ringTimeout);
        pulse.cancel();
        pulse = null;
        face.setBackground(null);
        face.setPadding(0, 0, 0, 0);
        if (!Prefs.enabled(this)) { stopSelf(); return; }   // it was hidden before the alarm
        applyStyle();
        update();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void applyStyle() {
        int corner = Prefs.corner(this);
        int sizeSp = Prefs.SIZES_SP[Prefs.size(this)];
        int alpha = Prefs.OPACITY_PCT[Prefs.opacity(this)] * 255 / 100;
        boolean ringing = pulse != null;
        clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, ringing ? sizeSp * 1.8f : sizeSp);
        if (!ringing) clock.setTextColor(Color.argb(alpha, 255, 255, 255));   // else the pulse sets it
        String msg = Prefs.alarmMessage(this);
        message.setText(msg);
        message.setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.max(16, sizeSp));
        message.setVisibility(ringing && !msg.isEmpty() ? View.VISIBLE : View.GONE);

        int g;
        switch (corner) {
            case 1:  g = Gravity.TOP | Gravity.LEFT; break;
            case 2:  g = Gravity.BOTTOM | Gravity.RIGHT; break;
            case 3:  g = Gravity.BOTTOM | Gravity.LEFT; break;
            default: g = Gravity.TOP | Gravity.RIGHT;
        }
        lp.gravity = g;
        face.setGravity(g & Gravity.HORIZONTAL_GRAVITY_MASK);   // message lines up with the screen edge
        // Keep inside the TV-safe area (~3-5% overscan margin).
        float d = getResources().getDisplayMetrics().density;
        baseX = Math.round(32 * d);
        baseY = Math.round(20 * d);
        lp.x = baseX;
        lp.y = baseY;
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
        try { wm.updateViewLayout(face, lp); } catch (IllegalArgumentException ignored) {}
    }

    private void goForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Clock overlay", NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.icon)
                .setContentTitle("Subtle Clock is showing")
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
        handler.removeCallbacks(ringTimeout);
        if (pulse != null) { pulse.cancel(); pulse = null; }
        if (running == this) running = null;
        if (face != null) {
            try { unregisterReceiver(timeReceiver); } catch (IllegalArgumentException ignored) {}
            try { wm.removeView(face); } catch (IllegalArgumentException ignored) {}
            face = null;
            clock = null;
        }
        super.onDestroy();
    }
}
