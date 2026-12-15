package dev.mahmoud.touchbridge;

import java.util.ArrayList;
import java.util.List;

/**
 * Per-app profiles: which region to mirror and where the panel sits, for one app.
 * Format: pkg|regionName|x|y|w|h   entries joined by ';'
 * Pure logic on purpose: it is unit tested on the JVM.
 */
public final class Profiles {

    public static class P {
        public String pkg = "";
        public String region = "";
        public int x = -1, y = -1, w = -1, h = -1;
    }

    private Profiles() {
    }

    public static List<P> parse(String raw) {
        List<P> out = new ArrayList<P>();
        if (raw == null || raw.isEmpty()) {
            return out;
        }
        for (String part : raw.split(";")) {
            if (part.isEmpty()) {
                continue;
            }
            String[] f = part.split("\\|", -1);
            if (f.length < 6) {
                continue;
            }
            P p = new P();
            p.pkg = f[0];
            p.region = f[1];
            p.x = num(f[2], -1);
            p.y = num(f[3], -1);
            p.w = num(f[4], -1);
            p.h = num(f[5], -1);
            if (!p.pkg.isEmpty()) {
                out.add(p);
            }
        }
        return out;
    }

    private static int num(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    public static String join(List<P> list) {
        StringBuilder sb = new StringBuilder();
        for (P p : list) {
            if (p == null || p.pkg == null || p.pkg.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(clean(p.pkg)).append('|')
                    .append(clean(p.region)).append('|')
                    .append(p.x).append('|')
                    .append(p.y).append('|')
                    .append(p.w).append('|')
                    .append(p.h);
        }
        return sb.toString();
    }

    private static String clean(String s) {
        if (s == null) {
            return "";
        }
        return s.replace('|', ' ').replace(';', ' ').trim();
    }

    public static P get(String raw, String pkg) {
        if (pkg == null) {
            return null;
        }
        for (P p : parse(raw)) {
            if (p.pkg.equals(pkg)) {
                return p;
            }
        }
        return null;
    }

    public static String put(String raw, P value) {
        List<P> list = parse(raw);
        boolean found = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).pkg.equals(value.pkg)) {
                list.set(i, value);
                found = true;
            }
        }
        if (!found) {
            list.add(value);
        }
        return join(list);
    }

    public static String remove(String raw, String pkg) {
        List<P> list = parse(raw);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).pkg.equals(pkg)) {
                list.remove(i);
            }
        }
        return join(list);
    }
}
