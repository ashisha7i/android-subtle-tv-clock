package com.subtleclock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Brings the clock and alarm back after a restart or update, and follows clock changes. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            if (Prefs.alarmMode(context) != Alarm.OFF) Alarm.reset(context);
            return;
        }
        Alarm.sync(context);
        if (!Intent.ACTION_TIME_CHANGED.equals(action)) ClockService.start(context);
    }
}
