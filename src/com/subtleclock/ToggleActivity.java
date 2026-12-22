package com.subtleclock;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

/**
 * Invisible "Clock on/off" tile in the TV's apps row: opening it flips the clock
 * and returns straight to where you were. Works with any remote.
 */
public class ToggleActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Settings.canDrawOverlays(this)) {
            startActivity(new Intent(this, MainActivity.class));
        } else {
            boolean stoppedAlarm = ClockService.shortcut(this);
            String msg = stoppedAlarm ? "Alarm stopped" : Prefs.enabled(this) ? "Clock on" : "Clock off";
            Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_SHORT).show();
        }
        finish();
    }
}
