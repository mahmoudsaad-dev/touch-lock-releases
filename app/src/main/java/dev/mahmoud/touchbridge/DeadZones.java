package dev.mahmoud.touchbridge;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * The result of the dead-zone test: a grid over the screen, and which cells did not respond.
 * Format: cols,rows,deadIndexes...  (dead indexes comma separated, sorted)
 * Pure logic on purpose: it is unit tested on the JVM.
 */
public final class DeadZones {

    private DeadZones() {
    }

    public static List<Integer> parse(String raw) {
        List<Integer> out = new ArrayList<Integer>();
        if (raw == null || raw.isEmpty()) {
            return out;
        }
        String[] f = raw.split(",");
        if (f.length < 3) {
            return out;
        }
        for (int i = 2; i < f.length; i++) {
            try {
                out.add(Integer.parseInt(f[i].trim()));
            } catch (Exception ignored) {
            }
        }
        return out;
    }

    public static int cols(String raw) {
        return part(raw, 0, 6);
    }

    public static int rows(String raw) {
        return part(raw, 1, 10);
    }

    private static int part(String raw, int index, int def) {
        if (raw == null || raw.isEmpty()) {
            return def;
        }
        String[] f = raw.split(",");
        if (f.length <= index) {
            return def;
        }
        try {
            int v = Integer.parseInt(f[index].trim());
            return v <= 0 ? def : v;
        } catch (Exception e) {
            return def;
        }
    }

    public static String join(int cols, int rows, List<Integer> dead) {
        StringBuilder sb = new StringBuilder();
        sb.append(cols).append(',').append(rows);
        TreeSet<Integer> sorted = new TreeSet<Integer>();
        for (Integer i : dead) {
            if (i != null && i >= 0 && i < cols * rows) {
                sorted.add(i);
            }
        }
        for (Integer i : sorted) {
            sb.append(',').append(i);
        }
        return sb.toString();
    }

    /** The box that contains every dead cell, normalized 0..1, or null when nothing is dead. */
    public static float[] boundingBox(int cols, int rows, List<Integer> dead) {
        if (cols <= 0 || rows <= 0 || dead == null || dead.isEmpty()) {
            return null;
        }
        int minC = cols, maxC = -1, minR = rows, maxR = -1;
        for (Integer i : dead) {
            if (i == null || i < 0 || i >= cols * rows) {
                continue;
            }
            int c = i % cols;
            int r = i / cols;
            if (c < minC) {
                minC = c;
            }
            if (c > maxC) {
                maxC = c;
            }
            if (r < minR) {
                minR = r;
            }
            if (r > maxR) {
                maxR = r;
            }
        }
        if (maxC < 0) {
            return null;
        }
        return new float[]{
                minC / (float) cols,
                minR / (float) rows,
                (maxC + 1) / (float) cols,
                (maxR + 1) / (float) rows
        };
    }

    public static int count(String raw) {
        return parse(raw).size();
    }
}
