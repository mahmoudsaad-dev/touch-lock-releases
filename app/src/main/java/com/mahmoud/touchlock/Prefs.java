package com.mahmoud.touchlock;

import android.content.Context;
import android.content.SharedPreferences;

public final class Prefs {
    private static final String NAME = "touchlock";

    private Prefs() {
    }

    public static SharedPreferences get(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public static boolean b(Context c, String key, boolean def) {
        return get(c).getBoolean(key, def);
    }

    public static int i(Context c, String key, int def) {
        return get(c).getInt(key, def);
    }

    public static void setB(Context c, String key, boolean value) {
        get(c).edit().putBoolean(key, value).apply();
    }

    public static void setI(Context c, String key, int value) {
        get(c).edit().putInt(key, value).apply();
    }

    public static boolean locked(Context c) {
        return b(c, "locked", false);
    }

    public static void setLocked(Context c, boolean value) {
        setB(c, "locked", value);
    }
}
