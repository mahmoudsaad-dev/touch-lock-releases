package dev.mahmoud.touchbridge;

import java.util.ArrayList;
import java.util.List;

/**
 * Recorded tap sequences. Coordinates are normalized 0..1 inside the region, so a macro works
 * at any panel size. Format: x,y,delay;x,y,delay  (delay in ms before this tap).
 * Pure logic on purpose: it is unit tested on the JVM.
 */
public final class Macros {

    public static final long MIN_DELAY = 40L;
    public static final long MAX_DELAY = 5000L;

    public static class Step {
        public float x, y;
        public long delay;
    }

    private Macros() {
    }

    public static List<Step> parse(String raw) {
        List<Step> out = new ArrayList<Step>();
        if (raw == null || raw.isEmpty()) {
            return out;
        }
        for (String part : raw.split(";")) {
            if (part.isEmpty()) {
                continue;
            }
            String[] f = part.split(",");
            if (f.length < 3) {
                continue;
            }
            try {
                Step s = new Step();
                s.x = clamp01(Float.parseFloat(f[0].trim()) / 10000f);
                s.y = clamp01(Float.parseFloat(f[1].trim()) / 10000f);
                s.delay = clampDelay(Long.parseLong(f[2].trim()));
                out.add(s);
            } catch (Exception ignored) {
            }
        }
        return out;
    }

    public static String join(List<Step> list) {
        StringBuilder sb = new StringBuilder();
        for (Step s : list) {
            if (s == null) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(round(s.x)).append(',')
                    .append(round(s.y)).append(',')
                    .append(clampDelay(s.delay));
        }
        return sb.toString();
    }

    private static String round(float v) {
        return String.valueOf(Math.round(clamp01(v) * 10000f));
    }

    /** Parsed coordinates come back as 0..1 even when stored as 0..10000. */
    public static float clamp01(float v) {
        if (v < 0f) {
            return 0f;
        }
        return v > 1f ? 1f : v;
    }

    public static long clampDelay(long d) {
        if (d < MIN_DELAY) {
            return MIN_DELAY;
        }
        return d > MAX_DELAY ? MAX_DELAY : d;
    }

    /** Start time of step i in the gesture timeline: the sum of the delays before it. */
    public static long startTime(List<Step> list, int index) {
        long t = 0;
        for (int i = 0; i <= index && i < list.size(); i++) {
            t += clampDelay(list.get(i).delay);
        }
        return t;
    }

    /** Total length of the recorded gesture, clamped to what Android accepts (60s). */
    public static long totalDuration(List<Step> list) {
        long t = 0;
        for (Step s : list) {
            t += clampDelay(s.delay);
        }
        return Math.min(t + 60L, 59000L);
    }
}
