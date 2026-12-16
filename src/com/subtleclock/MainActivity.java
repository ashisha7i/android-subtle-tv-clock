package com.subtleclock;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Remote-friendly settings screen.
 * Up/Down picks a row (highlighted in white), Left/Right changes its value, OK selects.
 * Note: no lambdas anywhere; this project compiles with plain javac against android.jar.
 */
public class MainActivity extends Activity {
    private static final int GRANT = 0, SHOW = 1, POSITION = 2, SIZE = 3, OPACITY = 4,
            SHORTCUT = 5, ACCESS = 6, CLEAR = 7, PHONE = 8, COUNT = 9;

    private final Row[] rows = new Row[COUNT];
    private TextView status, hint, phoneUrl;
    private boolean learning;
    private int swallowUp = -1;

    private final SharedPreferences.OnSharedPreferenceChangeListener prefsChanged =
            new SharedPreferences.OnSharedPreferenceChangeListener() {
                @Override public void onSharedPreferenceChanged(SharedPreferences p, String k) { refresh(); }
            };

    /** One selectable line: label on the left, value on the right. */
    private final class Row {
        final int id;
        final LinearLayout view;
        final TextView label, value;
        final String help;
        Row(int id, String labelText, String help) {
            this.id = id;
            this.help = help;
            view = new LinearLayout(MainActivity.this);
            view.setOrientation(LinearLayout.HORIZONTAL);
            view.setGravity(Gravity.CENTER_VERTICAL);
            view.setFocusable(true);
            view.setClickable(true);
            view.setPadding(dp(18), 0, dp(18), 0);
            view.setBackground(rowBackground());

            label = text(labelText, 17, false);
            label.setTextColor(colors(Color.rgb(20, 20, 24), Color.rgb(190, 190, 198)));
            value = text("", 17, true);
            value.setTextColor(colors(Color.rgb(20, 20, 24), Color.WHITE));
            value.setGravity(Gravity.END);
            view.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
            view.addView(value, new LinearLayout.LayoutParams(-2, -2));
        }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.rgb(14, 14, 17));
        // Stay inside the TV's safe area (~5% each side) and size columns by share, not fixed dp.
        root.setPadding(dp(48), dp(27), dp(48), dp(27));
        root.setBaselineAligned(false);

        // Left column: title, status and help for the highlighted row.
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setPadding(0, 0, dp(32), 0);
        TextView title = text("Subtle Clock", 30, true);
        title.setTextColor(Color.WHITE);
        left.addView(title);
        status = text("", 16, false);
        status.setTextColor(Color.rgb(150, 200, 255));
        status.setPadding(0, dp(10), 0, dp(16));
        left.addView(status);
        phoneUrl = text("", 15, false);
        phoneUrl.setTextColor(Color.WHITE);
        phoneUrl.setBackground(rounded(Color.rgb(30, 30, 36)));
        phoneUrl.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams up = new LinearLayout.LayoutParams(-2, -2);
        up.bottomMargin = dp(16);
        left.addView(phoneUrl, up);
        hint = text("", 16, false);
        hint.setTextColor(Color.rgb(175, 175, 182));
        hint.setLineSpacing(0, 1.2f);
        left.addView(hint);
        TextView keys = text("▲ ▼  choose     ◀ ▶  change\nOK  select     Back  close", 14, false);
        keys.setTextColor(Color.rgb(110, 110, 118));
        keys.setPadding(0, dp(24), 0, 0);
        left.addView(keys);
        TextView version = text("Version " + versionName(), 13, false);
        version.setTextColor(Color.rgb(90, 90, 98));
        version.setPadding(0, dp(12), 0, 0);
        left.addView(version);
        root.addView(left, new LinearLayout.LayoutParams(0, -2, 4f));

        // Right column: the rows.
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        rows[GRANT] = new Row(GRANT, "Allow clock on screen", "The TV needs permission to draw the clock over other apps. Press OK to open that setting.\n\nIf it doesn't open, run this from a computer:\nadb shell appops set com.subtleclock SYSTEM_ALERT_WINDOW allow");
        rows[SHOW] = new Row(SHOW, "Show clock", "Turns the clock on or off. It also starts by itself when the TV turns on.");
        rows[POSITION] = new Row(POSITION, "Position", "Which corner of the screen the clock sits in. Watch it move as you change this.");
        rows[SIZE] = new Row(SIZE, "Size", "How big the clock text is.");
        rows[OPACITY] = new Row(OPACITY, "Brightness", "How see-through the clock is. Lower is subtler.");
        rows[SHORTCUT] = new Row(SHORTCUT, "Remote shortcut", "Hold a remote button for about a second, in any app, to show or hide the clock. A quick press still does what it normally does.\n\n◀ ▶ switches between \"Hold Back\" and off. Press OK to choose a different button.");
        rows[ACCESS] = new Row(ACCESS, "Turn on shortcut", "Android needs you to allow the shortcut once. Press OK, open \"Subtle Clock remote shortcut\" and switch it on.\n\nIf it's greyed out, run this from a computer:\nadb shell settings put secure enabled_accessibility_services com.subtleclock/.KeyService");
        rows[CLEAR] = new Row(CLEAR, "Remove shortcut", "Stop using a remote button for the clock.");
        rows[PHONE] = new Row(PHONE, "Phone control", "Change these settings from a phone or computer on the same Wi-Fi: open the address shown on the left in its web browser.\n\nTurn this off if you don't want anyone on your Wi-Fi to change the clock.");

        for (int i = 0; i < COUNT; i++) {
            final Row r = rows[i];
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(50));
            p.bottomMargin = dp(8);
            list.addView(r.view, p);
            r.view.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { select(r.id, +1, true); }
            });
            r.view.setOnKeyListener(new View.OnKeyListener() {
                @Override public boolean onKey(View v, int code, KeyEvent e) {
                    if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
                    if (e.getAction() == KeyEvent.ACTION_DOWN) {
                        select(r.id, code == KeyEvent.KEYCODE_DPAD_RIGHT ? +1 : -1, false);
                    }
                    return true;
                }
            });
            r.view.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean has) {
                    v.animate().scaleX(has ? 1.02f : 1f).scaleY(has ? 1.02f : 1f).setDuration(120).start();
                    if (has && !learning) hint.setText(r.help);
                }
            });
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setPadding(dp(12), dp(12), dp(12), dp(12));
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(0, -2, 6f));

        setContentView(root);
        refresh();
        firstVisible().view.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Prefs.listen(this, prefsChanged);
        ClockService.start(this);
        refresh();
    }

    @Override
    protected void onPause() {
        Prefs.unlisten(this, prefsChanged);
        super.onPause();
    }

    /** OK (click) or Left/Right on a row. */
    private void select(int id, int dir, boolean ok) {
        switch (id) {
            case GRANT:    if (ok) requestOverlay(); break;
            case ACCESS:   if (ok) openAccessibility(); break;
            case SHOW:     ClockService.toggle(this); break;
            case POSITION: Prefs.setCorner(this, wrap(Prefs.corner(this) + dir, Prefs.CORNERS.length)); ClockService.start(this); break;
            case SIZE:     Prefs.setSize(this, wrap(Prefs.size(this) + dir, Prefs.SIZES_SP.length)); ClockService.start(this); break;
            case OPACITY:  Prefs.setOpacity(this, wrap(Prefs.opacity(this) + dir, Prefs.OPACITY_PCT.length)); ClockService.start(this); break;
            case SHORTCUT: if (ok) startLearning(); else cycleShortcut(dir); break;
            case PHONE:    Prefs.setPhone(this, !Prefs.phone(this)); break;
            case CLEAR:
                if (ok) { Prefs.setShortcutKey(this, 0); rows[SHORTCUT].view.requestFocus(); }
                break;
        }
        refresh();
    }

    private void refresh() {
        if (rows[SHOW] == null) return;
        boolean allowed = Settings.canDrawOverlays(this);
        int key = Prefs.shortcutKey(this);
        boolean shortcutOn = shortcutServiceOn();

        show(GRANT, !allowed);
        for (int id : new int[]{SHOW, POSITION, SIZE, OPACITY, SHORTCUT, PHONE}) show(id, allowed);
        show(ACCESS, allowed && key != 0 && !shortcutOn);
        show(CLEAR, allowed && key != 0 && !learning);

        rows[GRANT].value.setText("Open  ›");
        rows[ACCESS].value.setText("Open  ›");
        rows[CLEAR].value.setText("Remove");
        rows[SHOW].value.setText(Prefs.enabled(this) ? "‹  On  ›" : "‹  Off  ›");
        rows[PHONE].value.setText(Prefs.phone(this) ? "‹  On  ›" : "‹  Off  ›");
        String url = WebServer.url();
        if (allowed && Prefs.phone(this)) {
            phoneUrl.setVisibility(View.VISIBLE);
            phoneUrl.setText(url != null ? "📱  On your phone, open:\n" + url
                                         : "📱  Phone control: connect the TV to Wi-Fi first");
        } else {
            phoneUrl.setVisibility(View.GONE);
        }
        rows[POSITION].value.setText("‹  " + Prefs.CORNERS[Prefs.corner(this)] + "  ›");
        rows[SIZE].value.setText("‹  " + Prefs.SIZE_NAMES[Prefs.size(this)] + "  ›");
        rows[OPACITY].value.setText("‹  " + Prefs.OPACITY_PCT[Prefs.opacity(this)] + "%  ›");
        rows[SHORTCUT].value.setText(learning ? "Hold a button…"
                : key == 0 ? "‹  Off  ›" : "‹  Hold " + keyName(key) + "  ›");

        if (!allowed) status.setText("One step left: allow the clock to appear on screen.");
        else if (learning) status.setText("Hold the remote button you want to use…\n(tap Back to cancel)");
        else if (key != 0 && !shortcutOn) status.setText("Shortcut chosen. Turn it on below to finish.");
        else if (key != 0) status.setText("Hold " + keyName(key) + " in any app to show or hide the clock.");
        else status.setText(Prefs.enabled(this) ? "The clock is on. Press Back; it keeps running." : "The clock is off.");

        View f = getCurrentFocus();
        if (f == null || f.getVisibility() != View.VISIBLE) firstVisible().view.requestFocus();
    }

    // ---- Remote shortcut picking ----

    private void startLearning() {
        learning = true;
        hint.setText("Now press and HOLD the button you want for about a second.\n\n"
                + "Back works well: a quick press still goes back as usual, holding it toggles the clock.\n\n"
                + "The arrows, OK, Home and volume can't be used. Tap Back quickly to cancel.");
    }

    /** Left/Right on the shortcut row: Not set -> Hold Back -> (your custom button) -> ... */
    private void cycleShortcut(int dir) {
        int key = Prefs.shortcutKey(this);
        int[] options = (key == 0 || key == KeyEvent.KEYCODE_BACK)
                ? new int[]{0, KeyEvent.KEYCODE_BACK}
                : new int[]{0, KeyEvent.KEYCODE_BACK, key};
        int i = 0;
        for (int j = 0; j < options.length; j++) if (options[j] == key) i = j;
        Prefs.setShortcutKey(this, options[wrap(i + dir, options.length)]);
    }

    /**
     * While picking a shortcut, a button only counts once it has been HELD (~0.6 s).
     * That way Back can be chosen too: a quick tap of Back cancels instead.
     */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == swallowUp) {                     // rest of the hold that picked the shortcut
            if (e.getAction() == KeyEvent.ACTION_UP) swallowUp = -1;
            return true;
        }
        if (!learning) return super.dispatchKeyEvent(e);

        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getRepeatCount() > 0 && e.getEventTime() - e.getDownTime() >= 600) {
                if (reserved(code)) {
                    hint.setText("That button is needed to move around. Hold a different one, or tap Back to cancel.");
                } else {
                    Prefs.setShortcutKey(this, code);
                    learning = false;
                    swallowUp = code;
                    hint.setText(rows[SHORTCUT].help);
                    refresh();
                }
            }
            return true;
        }
        // Released too soon.
        if (code == KeyEvent.KEYCODE_BACK) {
            learning = false;
            hint.setText(rows[SHORTCUT].help);
            refresh();
        } else {
            hint.setText("Keep holding it a little longer, about one second.");
        }
        return true;
    }

    private static boolean reserved(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_HOME: case KeyEvent.KEYCODE_POWER:
            case KeyEvent.KEYCODE_VOLUME_UP: case KeyEvent.KEYCODE_VOLUME_DOWN:
                return true;
            default:
                return false;
        }
    }

    static String keyName(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_PROG_RED: return "Red";
            case KeyEvent.KEYCODE_PROG_GREEN: return "Green";
            case KeyEvent.KEYCODE_PROG_YELLOW: return "Yellow";
            case KeyEvent.KEYCODE_PROG_BLUE: return "Blue";
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: return "Play/Pause";
            case KeyEvent.KEYCODE_TV_INPUT: return "Input";
            case KeyEvent.KEYCODE_VOLUME_MUTE: return "Mute";
            case KeyEvent.KEYCODE_LAST_CHANNEL: return "Last channel";
        }
        String s = KeyEvent.keyCodeToString(code);
        if (!s.startsWith("KEYCODE_")) return "button " + code;
        s = s.substring(8).replace('_', ' ').toLowerCase();
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private boolean shortcutServiceOn() {
        String s = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return s != null && s.contains(getPackageName() + "/");
    }

    // ---- System settings ----

    private void requestOverlay() {
        if (!launch(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())))
                && !launch(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))) {
            hint.setText("This TV hides that setting. Run this from a computer:\nadb shell appops set com.subtleclock SYSTEM_ALERT_WINDOW allow");
        }
    }

    private void openAccessibility() {
        if (!launch(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))) {
            hint.setText("This TV hides that setting. Run this from a computer:\nadb shell settings put secure enabled_accessibility_services com.subtleclock/.KeyService");
        }
    }

    private boolean launch(Intent i) {
        try { startActivity(i); return true; } catch (ActivityNotFoundException e) { return false; }
    }

    // ---- Small helpers ----

    private void show(int id, boolean visible) { rows[id].view.setVisibility(visible ? View.VISIBLE : View.GONE); }

    private Row firstVisible() {
        for (Row r : rows) if (r.view.getVisibility() == View.VISIBLE) return r;
        return rows[SHOW];
    }

    private static int wrap(int v, int n) { return ((v % n) + n) % n; }

    private TextView text(String s, int sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setDuplicateParentStateEnabled(true);   // follow the row's focused state
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    private StateListDrawable rowBackground() {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, rounded(Color.WHITE));
        s.addState(new int[]{}, rounded(Color.rgb(30, 30, 36)));
        return s;
    }

    private GradientDrawable rounded(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(12));
        return g;
    }

    private static ColorStateList colors(int focused, int normal) {
        return new ColorStateList(new int[][]{{android.R.attr.state_focused}, {}}, new int[]{focused, normal});
    }

    private String versionName() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (Exception e) { return "?"; }
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
