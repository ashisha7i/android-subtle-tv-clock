package com.subtleclock;

import android.accessibilityservice.AccessibilityService;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Watches remote presses in every app. Holding the chosen shortcut button
 * for about a second shows or hides the clock. Short presses pass straight
 * through to whatever app is on screen.
 */
public class KeyService extends AccessibilityService {
    private static final long HOLD_MS = 700;
    private boolean fired;
    private long armedDownTime = -1;   // only act on holds whose first press we saw

    @Override
    protected boolean onKeyEvent(KeyEvent e) {
        int key = Prefs.shortcutKey(this);
        if (key == 0 || e.getKeyCode() != key) return false;

        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getRepeatCount() == 0) {
                fired = false;
                armedDownTime = e.getDownTime();
                return false;                       // let the app see a normal press
            }
            if (e.getDownTime() != armedDownTime) return false;
            if (!fired && e.getEventTime() - e.getDownTime() >= HOLD_MS) {
                fired = true;
                ClockService.toggle(this);
            }
            return true;                            // swallow auto-repeats while held
        }
        if (e.getAction() == KeyEvent.ACTION_UP && fired) {
            fired = false;
            return true;                            // long press was ours: don't trigger the app
        }
        return false;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() {}
}
