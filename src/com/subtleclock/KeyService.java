package com.subtleclock;

import android.accessibilityservice.AccessibilityService;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Watches remote presses in every app. Holding the chosen shortcut button
 * for about a second stops the alarm if it is going off, and otherwise shows
 * or hides the clock. Short presses pass straight
 * through to whatever app is on screen.
 *
 * Holds are detected with a timer, not with key auto-repeat: Android creates
 * repeat events after accessibility services have seen the key, so a service
 * only ever gets the press and the release.
 */
public class KeyService extends AccessibilityService {
    private static final String TAG = "SubtleClock";
    private static final long HOLD_MS = 700;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean held, fired;
    private long pressDownTime = -1;

    private final Runnable holdReached = new Runnable() {
        @Override public void run() {
            if (held && !fired) {
                fired = true;
                Log.d(TAG, "Shortcut held");
                ClockService.shortcut(KeyService.this);
            }
        }
    };

    @Override
    protected void onServiceConnected() {
        Log.d(TAG, "Shortcut service connected");
    }

    @Override
    protected boolean onKeyEvent(KeyEvent e) {
        int key = Prefs.shortcutKey(this);
        if (key == 0 || e.getKeyCode() != key) return false;
        Log.d(TAG, "key " + e.getKeyCode() + " action=" + e.getAction() + " repeat=" + e.getRepeatCount());

        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getRepeatCount() == 0 && e.getDownTime() != pressDownTime) {
                // A fresh press: let the app see it, and start the hold timer.
                pressDownTime = e.getDownTime();
                held = true;
                fired = false;
                handler.removeCallbacks(holdReached);
                handler.postDelayed(holdReached, HOLD_MS);
                return false;
            }
            return true;                            // any repeats while held: swallow
        }

        if (e.getAction() == KeyEvent.ACTION_UP) {
            held = false;
            handler.removeCallbacks(holdReached);
            if (fired) {
                fired = false;
                return true;                        // it was a hold: don't let the app act on it
            }
        }
        return false;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() {}
}
