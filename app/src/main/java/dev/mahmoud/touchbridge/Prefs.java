package dev.mahmoud.touchbridge;

import android.content.Context;
import android.content.SharedPreferences;

public final class Prefs {
    private static final String NAME = "touchbridge";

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

    public static String s(Context c, String key, String def) {
        String v = get(c).getString(key, def);
        return v == null ? def : v;
    }

    public static void setB(Context c, String key, boolean value) {
        get(c).edit().putBoolean(key, value).apply();
    }

    public static void setI(Context c, String key, int value) {
        get(c).edit().putInt(key, value).apply();
    }

    public static void setS(Context c, String key, String value) {
        get(c).edit().putString(key, value).apply();
    }
}
