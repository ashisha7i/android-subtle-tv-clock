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

    private Prefs() {}
}
