package com.subtleclock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Brings the clock back after the TV restarts or the app is updated. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        ClockService.start(context);
    }
}
