package com.subtleclock;

import android.content.Context;
import android.content.SharedPreferences;

/** Small settings holder shared by the activity and the service. */
final class Prefs {
    static final String[] CORNERS = {"Top right", "Top left", "Bottom right", "Bottom left"};
    static final int[] SIZES_SP = {14, 18, 24};
    static final String[] SIZE_NAMES = {"Small", "Medium", "Large"};
    static final int[] OPACITY_PCT = {30, 45, 60, 80};

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("clock", Context.MODE_PRIVATE);
    }

    static boolean enabled(Context c) { return sp(c).getBoolean("enabled", true); }
    static int corner(Context c)      { return sp(c).getInt("corner", 0); }
    static int size(Context c)        { return sp(c).getInt("size", 0); }
    static int opacity(Context c)     { return sp(c).getInt("opacity", 1); }

    static void setEnabled(Context c, boolean v) { sp(c).edit().putBoolean("enabled", v).apply(); }
    static void setCorner(Context c, int v)      { sp(c).edit().putInt("corner", v).apply(); }
    static void setSize(Context c, int v)        { sp(c).edit().putInt("size", v).apply(); }
    static void setOpacity(Context c, int v)     { sp(c).edit().putInt("opacity", v).apply(); }

    /** The alarm: mode (see Alarm), time of day, optional message, and the next moment it is due. */
    static int alarmMode(Context c)              { return sp(c).getInt("alarmMode", Alarm.OFF); }
    static int alarmHour(Context c)              { return sp(c).getInt("alarmHour", 7); }
    static int alarmMinute(Context c)            { return sp(c).getInt("alarmMinute", 0); }
    static String alarmMessage(Context c)        { return sp(c).getString("alarmMessage", ""); }
    static long alarmAt(Context c)               { return sp(c).getLong("alarmAt", 0); }
    static void setAlarmMode(Context c, int v)   { sp(c).edit().putInt("alarmMode", v).apply(); }
    static void setAlarmHour(Context c, int v)   { sp(c).edit().putInt("alarmHour", v).apply(); }
    static void setAlarmMinute(Context c, int v) { sp(c).edit().putInt("alarmMinute", v).apply(); }
    static void setAlarmMessage(Context c, String v) { sp(c).edit().putString("alarmMessage", v).apply(); }
    static void setAlarmAt(Context c, long v)    { sp(c).edit().putLong("alarmAt", v).apply(); }

    /** Remote key code that toggles the clock when held; 0 = no shortcut. */
    static int shortcutKey(Context c)            { return sp(c).getInt("shortcutKey", 0); }
    static void setShortcutKey(Context c, int v) { sp(c).edit().putInt("shortcutKey", v).apply(); }

    static void listen(Context c, SharedPreferences.OnSharedPreferenceChangeListener l) {
        sp(c).registerOnSharedPreferenceChangeListener(l);
    }
    static void unlisten(Context c, SharedPreferences.OnSharedPreferenceChangeListener l) {
        sp(c).unregisterOnSharedPreferenceChangeListener(l);
    }

    private Prefs() {}
}
