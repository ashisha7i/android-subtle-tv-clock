package com.subtleclock;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.text.format.DateFormat;
import android.util.Log;

import java.util.Calendar;
import java.util.Date;

/**
 * The single alarm. Android's AlarmManager wakes the app at the set time, so nothing
 * runs or polls while waiting. Also the receiver that AlarmManager calls.
 */
public class Alarm extends BroadcastReceiver {
    static final int OFF = 0, ONCE = 1, DAILY = 2;
    static final String[] MODES = {"Off", "Once", "Every day"};
    private static final String TAG = "SubtleClock";
    /** An alarm noticed later than this (TV was unplugged, clock was wrong) counts as missed. */
    private static final long LATE_MS = 10 * 60 * 1000;

    /** The set time was reached. */
    @Override
    public void onReceive(Context c, Intent intent) {
        int mode = Prefs.alarmMode(c);
        if (mode == OFF) return;
        long late = System.currentTimeMillis() - Prefs.alarmAt(c);
        if (late < 0) { sync(c); return; }          // the TV's clock was moved back
        if (mode == ONCE) Prefs.setAlarmMode(c, OFF); else reset(c);
        Log.d(TAG, "Alarm due, late by " + late + " ms");
        if (late <= LATE_MS) ClockService.ring(c);
    }

    /** Settings (or the time zone) changed: work out the next occurrence and schedule it. */
    static void reset(Context c) {
        Calendar next = Calendar.getInstance();
        next.set(Calendar.HOUR_OF_DAY, Prefs.alarmHour(c));
        next.set(Calendar.MINUTE, Prefs.alarmMinute(c));
        next.set(Calendar.SECOND, 0);
        next.set(Calendar.MILLISECOND, 0);
        if (next.getTimeInMillis() <= System.currentTimeMillis()) next.add(Calendar.DAY_OF_YEAR, 1);
        Prefs.setAlarmAt(c, next.getTimeInMillis());
        schedule(c);
    }

    /** Re-register after a restart, update or clock change, which can drop scheduled alarms. */
    static void sync(Context c) {
        int mode = Prefs.alarmMode(c);
        boolean missed = Prefs.alarmAt(c) < System.currentTimeMillis() - LATE_MS;
        if (mode == DAILY && missed) { reset(c); return; }
        if (mode == ONCE && missed) Prefs.setAlarmMode(c, OFF);
        schedule(c);
    }

    private static void schedule(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent fire = PendingIntent.getBroadcast(c, 0, new Intent(c, Alarm.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (Prefs.alarmMode(c) == OFF) { am.cancel(fire); return; }
        long at = Prefs.alarmAt(c);
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire);
        } catch (SecurityException e) {             // exact alarms not allowed: may be a little late
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire);
        }
        Log.d(TAG, "Alarm scheduled for " + new Date(at));
    }

    /** For example "Mon 7:30 AM". */
    static String nextText(Context c) {
        Date at = new Date(Prefs.alarmAt(c));
        return DateFormat.format("EEE", at) + " " + DateFormat.getTimeFormat(c).format(at);
    }
}
