package com.mahmoud.touchlock;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;

import java.util.Date;

/**
 * State and helpers for the strict lock ("القفل بالشروط"): the phone locks
 * (optionally after a delay) and nothing opens it until the time is up.
 *
 * Times are kept in elapsedRealtime so changing the clock does not end the
 * lock early. A reboot ends it on purpose: it is the emergency way out.
 */
public final class Strict {

    public static final String K_DELAY = "strictDelayMin";
    public static final String K_MINUTES = "strictMinutes";
    public static final String K_DARK = "strictDark";
    /** Pin the black lock screen (Android app pinning) so the shade and home are blocked. */
    public static final String K_PIN = "strictPin";
    /** Set once the pin request was shown for the running lock, so it isn't asked again and again. */
    public static final String K_PIN_ASKED = "strictPinAsked";
    /** Set once app pinning really started on this phone. */
    public static final String K_PIN_WORKED = "strictPinWorked";

    public static final int MAX_DELAY = 600;
    public static final int MAX_MINUTES = 720;

    private static final String K_START = "strictStartElapsed";
    private static final String K_UNTIL = "strictUntilElapsed";
    private static final String K_START_WALL = "strictStartWall";
    private static final String K_UNTIL_WALL = "strictUntilWall";
    private static final String K_BOOT = "strictBoot";
    private static final String K_SET_ELAPSED = "strictSetElapsed";
    /** Instant lock: no end time, only three volume-up presses open it. */
    private static final String K_VOLUME = "strictVolumeUnlock";

    /** How many volume-up presses in a row open the instant lock (the user can change it). */
    public static final String K_VOL_UNLOCK_PRESSES = "volUnlockPresses";
    public static final int DEFAULT_UNLOCK_PRESSES = 3;
    public static final int MIN_UNLOCK_PRESSES = 2;
    public static final int MAX_PRESSES = 10;
    private static final long[] volumePresses = new long[MAX_PRESSES];
    private static int volumeCount;

    public static int unlockPresses(Context c) {
        return clamp(Prefs.i(c, K_VOL_UNLOCK_PRESSES, DEFAULT_UNLOCK_PRESSES), MIN_UNLOCK_PRESSES);
    }

    private static int clamp(int v, int min) {
        return Math.max(min, Math.min(MAX_PRESSES, v));
    }

    /** Time allowed for a run of presses: at least 3 seconds, 0.7 s per press. */
    public static long windowMs(int presses) {
        return Math.max(3000L, presses * 700L);
    }

    public static long unlockWindowMs(Context c) {
        return windowMs(unlockPresses(c));
    }

    /** Arabic digits for the labels, e.g. 3 -> ٣. */
    public static String ar(int n) {
        String d = "٠١٢٣٤٥٦٧٨٩";
        StringBuilder b = new StringBuilder();
        for (char ch : String.valueOf(n).toCharArray()) {
            b.append(d.charAt(ch - '0'));
        }
        return b.toString();
    }

    /** "دوس رفع الصوت ٣ مرات ورا بعض عشان تفتح" with the current count. */
    public static String unlockHint(Context c) {
        return Unlock.hint(c);
    }

    private Strict() {
    }

    private static int bootCount(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
    }

    public static void schedule(Context c, int delayMinutes, int minutes) {
        long now = SystemClock.elapsedRealtime();
        long wall = System.currentTimeMillis();
        long delayMs = delayMinutes * 60L * 1000L;
        long lengthMs = minutes * 60L * 1000L;
        Prefs.get(c).edit()
                .putLong(K_START, now + delayMs)
                .putLong(K_UNTIL, now + delayMs + lengthMs)
                .putLong(K_START_WALL, wall + delayMs)
                .putLong(K_UNTIL_WALL, wall + delayMs + lengthMs)
                .putInt(K_BOOT, bootCount(c))
                .putLong(K_SET_ELAPSED, now)
                .putBoolean(K_VOLUME, false)
                .putBoolean(K_PIN_ASKED, false)
                .commit();
    }

    /**
     * Instant lock from the floating button: starts now, has no
     * end time, and only opens with the set number of volume-up presses in a
     * row (three by default), or a restart.
     */
    /**
     * Whether Android's app pinning ("Pin windows" on Samsung) is turned on:
     * 1 on, 0 off, -1 the phone won't say.
     */
    public static int pinningSetting(Context c) {
        try {
            return Settings.System.getInt(c.getContentResolver(), "lock_to_app_enabled") != 0 ? 1 : 0;
        } catch (Settings.SettingNotFoundException e) {
            return 0;
        } catch (Exception e) {
            return -1;
        }
    }

    /** Pinning is on, or it already worked once on this phone. */
    public static boolean pinReady(Context c) {
        return pinningSetting(c) == 1 || Prefs.b(c, K_PIN_WORKED, false);
    }

    /** The user wants pinning but the phone's setting for it looks off. */
    /** Screen pinning for the black lock. Off unless the user turns it on. */
    public static boolean pinOn(Context c) {
        return Prefs.b(c, K_PIN, false);
    }

    public static boolean pinNeedsSetup(Context c) {
        return pinOn(c) && !pinReady(c);
    }

    /**
     * If the user said yes to Android's pin question after the lock already
     * ended, Android pins whatever screen of ours is showing. Undo that.
     */
    public static void unpinIfStray(android.app.Activity act) {
        if (scheduled(act)) {
            return;
        }
        try {
            android.app.ActivityManager am =
                    (android.app.ActivityManager) act.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null && am.getLockTaskModeState() != android.app.ActivityManager.LOCK_TASK_MODE_NONE) {
                act.stopLockTask();
            }
        } catch (Exception ignored) {
        }
    }

    /** Opens the screen with the pinning switch, or the security settings. */
    public static void openPinSettings(Context c) {
        Intent[] tries = {
                new Intent().setClassName("com.android.settings",
                        "com.android.settings.Settings$ScreenPinningSettingsActivity"),
                new Intent(Settings.ACTION_SECURITY_SETTINGS),
                new Intent(Settings.ACTION_SETTINGS)
        };
        for (Intent i : tries) {
            if (!(c instanceof android.app.Activity)) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            try {
                c.startActivity(i);
                return;
            } catch (Exception ignored) {
            }
        }
    }

    public static void lockNowUntilVolume(Context c) {
        if (!Premium.allowLock(c)) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        long wall = System.currentTimeMillis();
        Prefs.get(c).edit()
                .putLong(K_START, now)
                .putLong(K_UNTIL, Long.MAX_VALUE / 4)
                .putLong(K_START_WALL, wall)
                .putLong(K_UNTIL_WALL, Long.MAX_VALUE / 4)
                .putInt(K_BOOT, bootCount(c))
                .putLong(K_SET_ELAPSED, now)
                .putBoolean(K_VOLUME, true)
                .putBoolean(K_PIN_ASKED, false)
                .commit();
        resetVolume();
        Intent i = new Intent(c, StrictService.class).setAction(StrictService.ACTION_START);
        try {
            c.startForegroundService(i);
        } catch (Exception e) {
            c.startService(i);
        }
    }

    /** True when the running lock is the instant one that opens with the volume key. */
    public static boolean volumeMode(Context c) {
        return Prefs.get(c).getBoolean(K_VOLUME, false);
    }

    /**
     * Handles a key during the instant lock. Volume up is counted and
     * swallowed; any other key starts the count again. Returns true when the
     * key should not go any further.
     */
    public static boolean handleVolumeKey(Context c, android.view.KeyEvent event) {
        if (!volumeMode(c) || !active(c)) {
            return false;
        }
        return watcher(c).onKey(event);
    }

    private static Unlock.Watcher watcher;

    private static synchronized Unlock.Watcher watcher(Context c) {
        if (watcher == null) {
            final Context app = c.getApplicationContext();
            watcher = new Unlock.Watcher(app, new Runnable() {
                @Override
                public void run() {
                    unlockNow(app);
                }
            });
        }
        return watcher;
    }

    /** The instant lock opens by itself after the minutes set in "طرق الفك", if that's on. */
    public static boolean autoTimeUp(Context c) {
        int m = Unlock.autoMinutes(c);
        return m > 0 && active(c) && volumeMode(c)
                && SystemClock.elapsedRealtime() - Prefs.get(c).getLong(K_START, 0L) >= m * 60000L;
    }

    public static synchronized void resetVolume() {
        volumeCount = 0;
    }

    /**
     * Counts a volume-up press during the instant lock. The third press within
     * the time window opens the phone. Returns true when it opened.
     */
    public static synchronized boolean volumeUpPressed(Context c) {
        if (!active(c) || !volumeMode(c)) {
            return false;
        }
        int need = unlockPresses(c);
        long now = SystemClock.uptimeMillis();
        if (volumeCount > 0 && now - volumePresses[0] > windowMs(need)) {
            volumeCount = 0;
        }
        volumePresses[volumeCount++] = now;
        if (volumeCount < need) {
            return false;
        }
        volumeCount = 0;
        return unlockNow(c);
    }

    /**
     * Opens the instant lock (volume presses or the 3-second hold on the top
     * right corner). The timed lock can't be opened this way.
     */
    public static synchronized boolean unlockNow(Context c) {
        if (!active(c) || !volumeMode(c)) {
            return false;
        }
        volumeCount = 0;
        clear(c);
        try {
            c.startService(new Intent(c, StrictService.class).setAction(StrictService.ACTION_CHECK));
        } catch (Exception ignored) {
        }
        return true;
    }

    public static void clear(Context c) {
        Prefs.get(c).edit()
                .remove(K_START)
                .remove(K_UNTIL)
                .remove(K_START_WALL)
                .remove(K_UNTIL_WALL)
                .remove(K_BOOT)
                .remove(K_SET_ELAPSED)
                .remove(K_VOLUME)
                .remove(K_PIN_ASKED)
                .commit();
    }

    /** True while a strict lock is waiting to start or running. */
    public static boolean scheduled(Context c) {
        SharedPreferences p = Prefs.get(c);
        long until = p.getLong(K_UNTIL, 0L);
        if (until <= 0L) {
            return false;
        }
        long now = SystemClock.elapsedRealtime();
        boolean rebooted = p.getInt(K_BOOT, -2) != bootCount(c)
                || now < p.getLong(K_SET_ELAPSED, 0L)
                || System.currentTimeMillis() > p.getLong(K_UNTIL_WALL, 0L) + 60_000L;
        if (rebooted || now >= until) {
            // Time is up, or the phone restarted since the lock started
            // (a restart is the emergency way out).
            clear(c);
            return false;
        }
        return true;
    }

    public static boolean pending(Context c) {
        return scheduled(c) && SystemClock.elapsedRealtime() < Prefs.get(c).getLong(K_START, 0L);
    }

    public static boolean active(Context c) {
        return scheduled(c) && SystemClock.elapsedRealtime() >= Prefs.get(c).getLong(K_START, 0L);
    }

    public static long startWall(Context c) {
        return Prefs.get(c).getLong(K_START_WALL, 0L);
    }

    public static long untilWall(Context c) {
        return Prefs.get(c).getLong(K_UNTIL_WALL, 0L);
    }

    public static String clock(Context c, long wall) {
        return android.text.format.DateFormat.getTimeFormat(c).format(new Date(wall));
    }

    public static boolean ignoringBattery(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(c.getPackageName());
    }

    public static void launchActivity(Context c) {
        launchActivity(c, false);
    }

    /** With askFingerprint, the lock screen asks for the phone's fingerprint. */
    public static void launchActivity(Context c, boolean askFingerprint) {
        Intent i = new Intent(c, StrictLockActivity.class)
                .putExtra(StrictLockActivity.EXTRA_BIO, askFingerprint)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        try {
            c.startActivity(i);
        } catch (Exception ignored) {
        }
    }
}
