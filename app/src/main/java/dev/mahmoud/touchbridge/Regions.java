package dev.mahmoud.touchbridge;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/** The broken regions the user marked: any rectangle on the screen, saved normalized 0..1. */
public final class Regions {

    public static class R {
        public String name;
        public float l, t, r, b;

        public int widthPx(int screenW) {
            return Math.max(1, Math.round((r - l) * screenW));
        }

        public int heightPx(int screenH) {
            return Math.max(1, Math.round((b - t) * screenH));
        }
    }

    private Regions() {
    }

    public static List<R> load(Context c) {
        List<R> out = new ArrayList<R>();
        String raw = Prefs.s(c, "regions", "");
        if (raw.isEmpty()) {
            return out;
        }
        for (String part : raw.split(";")) {
            if (part.isEmpty()) {
                continue;
            }
            String[] f = part.split("\\|");
            if (f.length < 5) {
                continue;
            }
            try {
                R r = new R();
                r.name = f[0];
                r.l = Integer.parseInt(f[1]) / 10000f;
                r.t = Integer.parseInt(f[2]) / 10000f;
                r.r = Integer.parseInt(f[3]) / 10000f;
                r.b = Integer.parseInt(f[4]) / 10000f;
                out.add(r);
            } catch (Exception ignored) {
            }
        }
        return out;
    }

    public static void save(Context c, List<R> list) {
        StringBuilder sb = new StringBuilder();
        for (R r : list) {
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(clean(r.name)).append('|')
                    .append(Math.round(r.l * 10000)).append('|')
                    .append(Math.round(r.t * 10000)).append('|')
                    .append(Math.round(r.r * 10000)).append('|')
                    .append(Math.round(r.b * 10000));
        }
        Prefs.setS(c, "regions", sb.toString());
    }

    private static String clean(String s) {
        if (s == null || s.trim().isEmpty()) {
            return "منطقة";
        }
        return s.replace('|', ' ').replace(';', ' ').trim();
    }

    public static void upsert(Context c, String name, float l, float t, float r, float b) {
        List<R> list = load(c);
        boolean found = false;
        for (R x : list) {
            if (x.name.equals(name)) {
                x.l = l;
                x.t = t;
                x.r = r;
                x.b = b;
                found = true;
            }
        }
        if (!found) {
            R x = new R();
            x.name = clean(name);
            x.l = l;
            x.t = t;
            x.r = r;
            x.b = b;
            list.add(x);
        }
        save(c, list);
    }

    public static void remove(Context c, String name) {
        List<R> list = load(c);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).name.equals(name)) {
                list.remove(i);
            }
        }
        save(c, list);
    }

    public static R selected(Context c) {
        List<R> list = load(c);
        if (list.isEmpty()) {
            return null;
        }
        int i = Prefs.i(c, "selRegion", 0);
        if (i < 0 || i >= list.size()) {
            i = 0;
        }
        return list.get(i);
    }

    public static int selectedIndex(Context c) {
        List<R> list = load(c);
        if (list.isEmpty()) {
            return 0;
        }
        int i = Prefs.i(c, "selRegion", 0);
        return (i < 0 || i >= list.size()) ? 0 : i;
    }

    public static void cycle(Context c) {
        List<R> list = load(c);
        if (list.size() <= 1) {
            return;
        }
        Prefs.setI(c, "selRegion", (selectedIndex(c) + 1) % list.size());
    }
}
