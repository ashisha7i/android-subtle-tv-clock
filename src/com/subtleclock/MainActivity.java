package com.subtleclock;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Remote-friendly settings screen. Open it once; after that the clock runs on its own. */
public class MainActivity extends Activity {
    private TextView status;
    private Button toggle, corner, size, opacity, grant;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.rgb(18, 18, 20));
        int pad = dp(48);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Subtle Clock");
        title.setTextSize(28);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(15);
        status.setTextColor(Color.rgb(170, 170, 170));
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(12), 0, dp(24));
        root.addView(status);

        // Plain listener instead of lambdas: android.jar can't compile Java 8 lambdas with javac directly.
        android.view.View.OnClickListener click = new android.view.View.OnClickListener() {
            @Override public void onClick(android.view.View v) { onButton(v); }
        };
        grant = button(root, click);
        toggle = button(root, click);
        corner = button(root, click);
        size = button(root, click);
        opacity = button(root, click);

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        ClockService.start(this);
        refresh();
    }

    private void onButton(android.view.View v) {
        if (v == grant) {
            requestOverlay();
        } else if (v == toggle) {
            boolean on = !Prefs.enabled(this);
            Prefs.setEnabled(this, on);
            if (on) ClockService.start(this); else ClockService.stop(this);
            refresh();
        } else if (v == corner) {
            Prefs.setCorner(this, (Prefs.corner(this) + 1) % Prefs.CORNERS.length);
            restyle();
        } else if (v == size) {
            Prefs.setSize(this, (Prefs.size(this) + 1) % Prefs.SIZES_SP.length);
            restyle();
        } else if (v == opacity) {
            Prefs.setOpacity(this, (Prefs.opacity(this) + 1) % Prefs.OPACITY_PCT.length);
            restyle();
        }
    }

    private void restyle() { ClockService.start(this); refresh(); }

    private void refresh() {
        boolean allowed = Settings.canDrawOverlays(this);
        grant.setVisibility(allowed ? Button.GONE : Button.VISIBLE);
        grant.setText("Allow \"Display over other apps\"");
        toggle.setEnabled(allowed);
        corner.setEnabled(allowed);
        size.setEnabled(allowed);
        opacity.setEnabled(allowed);
        toggle.setText("Clock: " + (Prefs.enabled(this) ? "ON" : "OFF"));
        corner.setText("Position: " + Prefs.CORNERS[Prefs.corner(this)]);
        size.setText("Size: " + Prefs.SIZE_NAMES[Prefs.size(this)]);
        opacity.setText("Opacity: " + Prefs.OPACITY_PCT[Prefs.opacity(this)] + "%");
        status.setText(allowed
                ? "The clock stays on top of every app and starts with the TV.\nPress Back to leave; it keeps running."
                : "This TV needs permission to draw over other apps.\nIf the button below does nothing, grant it from a computer with:\n"
                  + "adb shell appops set com.subtleclock SYSTEM_ALERT_WINDOW allow");
        (allowed ? toggle : grant).requestFocus();
    }

    private void requestOverlay() {
        Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName()));
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            try { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)); }
            catch (ActivityNotFoundException e2) {
                status.setText("This TV hides that setting. Grant it from a computer:\n"
                        + "adb shell appops set com.subtleclock SYSTEM_ALERT_WINDOW allow");
            }
        }
    }

    private Button button(LinearLayout parent, android.view.View.OnClickListener l) {
        Button btn = new Button(this);
        btn.setAllCaps(false);
        btn.setTextSize(18);
        btn.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(420), LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(8);
        parent.addView(btn, p);
        return btn;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
