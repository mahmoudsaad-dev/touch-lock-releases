package dev.mahmoud.touchbridge;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;

import java.util.List;

/**
 * The only way an app can put a touch on the screen for the user: the accessibility service.
 * Nothing here runs on its own. Every stroke comes from a finger already on the panel.
 */
public final class TouchInjector {

    private static volatile BridgeA11yService service;

    private TouchInjector() {
    }

    static void attach(BridgeA11yService s) {
        service = s;
    }

    static void detach(BridgeA11yService s) {
        if (service == s) {
            service = null;
        }
    }

    public static boolean ready() {
        return service != null;
    }

    public static boolean stroke(Path path, long durationMs) {
        return strokes(new Path[]{path}, durationMs);
    }

    /** One gesture with several fingers at once (used for pinch). */
    public static boolean strokes(Path[] paths, long durationMs) {
        BridgeA11yService s = service;
        if (s == null || paths == null || paths.length == 0) {
            return false;
        }
        long d = Math.max(20L, Math.min(durationMs, 59000L));
        try {
            GestureDescription.Builder b = new GestureDescription.Builder();
            for (Path p : paths) {
                if (p != null) {
                    b.addStroke(new GestureDescription.StrokeDescription(p, 0L, d));
                }
            }
            return s.dispatchGesture(b.build(), null, null);
        } catch (Exception e) {
            return false;
        }
    }

    /** Replays a recorded sequence: one stroke per step, started at its recorded time. */
    public static boolean sequence(List<Macros.Step> steps, float l, float t, float r, float b,
                                   int screenW, int screenH) {
        BridgeA11yService s = service;
        if (s == null || steps == null || steps.isEmpty()) {
            return false;
        }
        try {
            GestureDescription.Builder gb = new GestureDescription.Builder();
            long total = Macros.totalDuration(steps);
            for (int i = 0; i < steps.size() && i < 10; i++) {
                Macros.Step st = steps.get(i);
                float x = (l + st.x * (r - l)) * screenW;
                float y = (t + st.y * (b - t)) * screenH;
                Path p = new Path();
                p.moveTo(x, y);
                long start = Macros.startTime(steps, i) - Macros.clampDelay(st.delay);
                start = Math.max(0L, Math.min(start, total - 60L));
                gb.addStroke(new GestureDescription.StrokeDescription(p, start, 60L));
            }
            return s.dispatchGesture(gb.build(), null, null);
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean global(int action) {
        BridgeA11yService s = service;
        if (s == null) {
            return false;
        }
        try {
            return s.performGlobalAction(action);
        } catch (Exception e) {
            return false;
        }
    }

    public static String foreground() {
        return BridgeA11yService.foreground;
    }
}
