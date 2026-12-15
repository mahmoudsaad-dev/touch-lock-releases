package dev.mahmoud.touchbridge;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Keeps the last crash on the phone so it can be read and sent, instead of guessing.
 * Writes one small text file in the app's own folder and hands the crash on to Android
 * as usual.
 */
public final class CrashLog {

    private static final String FILE = "last-crash.txt";
    private static final String STEPS = "steps.txt";
    private static final long MAX_CHARS = 6000;

    private CrashLog() {
    }

    public static void install(Context c) {
        final Context app = c.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    save(app, t, e);
                } catch (Throwable ignored) {
                }
                if (previous != null) {
                    previous.uncaughtException(t, e);
                }
            }
        });
    }

    /** Leaves a breadcrumb: the last one written tells us exactly where the app stopped. */
    public static void mark(Context c, String step) {
        try {
            String line = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date())
                    + "  " + step + "\n";
            String old = readSteps(c);
            String all = old + line;
            String[] parts = all.split("\n");
            if (parts.length > 60) {
                StringBuilder sb = new StringBuilder();
                for (int i = parts.length - 60; i < parts.length; i++) {
                    sb.append(parts[i]).append('\n');
                }
                all = sb.toString();
            }
            FileOutputStream out = new FileOutputStream(new File(c.getFilesDir(), STEPS), false);
            try {
                out.write(all.getBytes("UTF-8"));
            } finally {
                out.close();
            }
        } catch (Throwable ignored) {
        }
    }

    static String readSteps(Context c) {
        try {
            File f = new File(c.getFilesDir(), STEPS);
            if (!f.exists()) {
                return "";
            }
            FileInputStream in = new FileInputStream(f);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
            }
            in.close();
            return new String(bo.toByteArray(), "UTF-8");
        } catch (Throwable e) {
            return "";
        }
    }

    /** Records a handled error too, so it shows up in the report. */
    public static void record(Context c, Throwable e) {
        try {
            save(c.getApplicationContext(), Thread.currentThread(), e);
        } catch (Throwable ignored) {
        }
    }

    private static void save(Context c, Thread t, Throwable e) {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        pw.println(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
        pw.println("thread: " + (t == null ? "?" : t.getName()));
        pw.println("version: " + version(c));
        pw.println("device: " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL
                + " / API " + android.os.Build.VERSION.SDK_INT);
        pw.println();
        pw.println("--- آخر الخطوات ---");
        pw.println(readSteps(c));
        pw.println();
        if (e != null) {
            e.printStackTrace(pw);
        }
        pw.flush();
        String text = sw.toString();
        if (text.length() > MAX_CHARS) {
            text = text.substring(0, (int) MAX_CHARS);
        }
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(new File(c.getFilesDir(), FILE), false);
            out.write(text.getBytes("UTF-8"));
        } catch (Exception ignored) {
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static String version(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    /** The last crash, or an empty string when nothing was recorded. */
    public static String read(Context c) {
        File f = new File(c.getFilesDir(), FILE);
        if (!f.exists()) {
            return "";
        }
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
            }
            return new String(bo.toByteArray(), "UTF-8");
        } catch (Exception e) {
            return "";
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    public static void clear(Context c) {
        try {
            new File(c.getFilesDir(), FILE).delete();
        } catch (Exception ignored) {
        }
    }
}
