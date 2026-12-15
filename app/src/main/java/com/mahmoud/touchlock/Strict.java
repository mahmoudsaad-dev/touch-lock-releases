package com.mahmoud.touchlock;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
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

    /** Volume-up presses: on/off switch and the two counts the user can change. */
    public static final String K_VOL_LOCK_ON = "volLockOn";
    public static final String K_VOL_LOCK_PRESSES = "volLockPresses";
    public static final String K_VOL_UNLOCK_PRESSES = "volUnlockPresses";
    public static final int DEFAULT_LOCK_PRESSES = 5;
    public static final int DEFAULT_UNLOCK_PRESSES = 3;
    public static final int MIN_LOCK_PRESSES = 3;
    public static final int MIN_UNLOCK_PRESSES = 2;
    public static final int MAX_PRESSES = 10;
    private static final long[] volumePresses = new long[MAX_PRESSES];
    private static int volumeCount;

    /** True when pressing volume up a number of times locks the phone at once. */
    public static boolean volumeLockOn(Context c) {
        return Prefs.b(c, K_VOL_LOCK_ON, true);
    }

    public static int lockPresses(Context c) {
        return clamp(Prefs.i(c, K_VOL_LOCK_PRESSES, DEFAULT_LOCK_PRESSES), MIN_LOCK_PRESSES);
    }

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
        return "دوس رفع الصوت " + ar(unlockPresses(c)) + " مرات ورا بعض عشان تفتح";
    }

    /**
     * Counts volume-up presses while nothing is locked. When the count the
     * user set is reached in time, the instant lock starts. The key is never
     * swallowed here, so the volume still changes as usual.
     */
    public static synchronized boolean countLockPress(Context c, android.view.KeyEvent event) {
        if (!volumeLockOn(c) || scheduled(c)) {
            volumeCount = 0;
            return false;
        }
        boolean down = event.getAction() == android.view.KeyEvent.ACTION_DOWN;
        if (!down) {
            return false;
        }
        if (event.getKeyCode() != android.view.KeyEvent.KEYCODE_VOLUME_UP) {
            volumeCount = 0;
            return false;
        }
        if (event.getRepeatCount() != 0) {
            return false;
        }
        int need = lockPresses(c);
        long now = SystemClock.uptimeMillis();
        if (volumeCount > 0 && now - volumePresses[0] > windowMs(need)) {
            volumeCount = 0;
        }
        volumePresses[volumeCount++] = now;
        if (volumeCount < need) {
            return false;
        }
        volumeCount = 0;
        if (!Settings.canDrawOverlays(c)) {
            android.widget.Toast.makeText(c, "القفل محتاج إذن الظهور فوق التطبيقات",
                    android.widget.Toast.LENGTH_LONG).show();
            return false;
        }
        lockNowUntilVolume(c);
        return true;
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
                .commit();
    }

    /**
     * Instant lock (floating button or volume-up presses): starts now, has no
     * end time, and only opens with the set number of volume-up presses in a
     * row (three by default), or a restart.
     */
    public static void lockNowUntilVolume(Context c) {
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
        boolean down = event.getAction() == android.view.KeyEvent.ACTION_DOWN;
        if (event.getKeyCode() == android.view.KeyEvent.KEYCODE_VOLUME_UP) {
            if (down && event.getRepeatCount() == 0) {
                volumeUpPressed(c);
            }
            return true;
        }
        if (down) {
            resetVolume();
        }
        return false;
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
        clear(c);
        c.startService(new Intent(c, StrictService.class).setAction(StrictService.ACTION_CHECK));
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

    public static ComponentName admin(Context c) {
        return new ComponentName(c, AdminReceiver.class);
    }

    private static DevicePolicyManager dpm(Context c) {
        return (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE);
    }

    public static boolean isOwner(Context c) {
        DevicePolicyManager dpm = dpm(c);
        return dpm != null && dpm.isDeviceOwnerApp(c.getPackageName());
    }

    public static boolean isAdmin(Context c) {
        DevicePolicyManager dpm = dpm(c);
        return dpm != null && dpm.isAdminActive(admin(c));
    }

    /** Device Owner only: let our lock screen use full lock task mode. */
    public static void preparePolicies(Context c) {
        if (!isOwner(c)) {
            return;
        }
        DevicePolicyManager dpm = dpm(c);
        try {
            dpm.setLockTaskPackages(admin(c), new String[]{c.getPackageName()});
            if (Build.VERSION.SDK_INT >= 28) {
                // No home, no recents, no notifications, no power menu, no keyguard.
                dpm.setLockTaskFeatures(admin(c), DevicePolicyManager.LOCK_TASK_FEATURE_NONE);
            }
        } catch (SecurityException ignored) {
        }
    }

    /** True when the app can turn the screen off by itself. */
    public static boolean canTurnScreenOff(Context c) {
        return isAdmin(c) || (LockAccessibilityService.running() && Build.VERSION.SDK_INT >= 28);
    }

    /**
     * Turns the screen off right away: with device admin if it is on,
     * otherwise with the accessibility service (Android 9+).
     */
    public static void screenOff(Context c) {
        if (isAdmin(c)) {
            try {
                dpm(c).lockNow();
                return;
            } catch (SecurityException ignored) {
            }
        }
        LockAccessibilityService.lockScreen();
    }

    public static boolean ignoringBattery(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(c.getPackageName());
    }

    public static void launchActivity(Context c) {
        Intent i = new Intent(c, StrictLockActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        try {
            c.startActivity(i);
        } catch (Exception ignored) {
        }
    }
}
