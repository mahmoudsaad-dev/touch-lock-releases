package com.mahmoud.touchlock;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Reads the volume keys for the lock shortcut and the instant lock (volume up
 * pressed a set number of times), and swallows back / recents
 * while the screen is locked. During the strict lock it also: sends the user
 * back to the black lock screen whenever another app or the notification
 * shade opens (it looks only at which app opened, never at screen content),
 * and turns the screen off (Android 9+) when it wakes.
 */
public class LockAccessibilityService extends AccessibilityService {

    private static final long COMBO_MS = 1500L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean volumeUp;
    private boolean volumeDown;
    private Runnable comboRunnable;
    private long lastBounce;

    private static volatile LockAccessibilityService instance;

    /** True while the user has this service switched on in Accessibility settings. */
    public static boolean running() {
        return instance != null;
    }

    /** Turns the screen off like a power press. Android 9+ only. */
    public static boolean lockScreen() {
        LockAccessibilityService s = instance;
        if (s == null || Build.VERSION.SDK_INT < 28) {
            return false;
        }
        return s.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        instance = null;
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return;
        }
        if (!Strict.active(this)) {
            return;
        }
        CharSequence pkg = event.getPackageName();
        if (pkg == null || getPackageName().contentEquals(pkg)) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastBounce < 400L) {
            return;
        }
        lastBounce = now;
        if ("com.android.systemui".contentEquals(pkg)) {
            // Notification shade / quick settings: close it.
            if (Build.VERSION.SDK_INT >= 31) {
                performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
            } else {
                performGlobalAction(GLOBAL_ACTION_BACK);
            }
        }
        // Any other app (home, settings, recents...): back to the lock screen.
        Strict.launchActivity(this);
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        boolean locked = Prefs.locked(this);
        boolean strict = Strict.active(this);

        if (((locked && Prefs.b(this, "blockKeys", true)) || strict)
                && (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_APP_SWITCH)) {
            return true;
        }
        if (strict) {
            if (Strict.handleVolumeKey(this, event)) {
                // Instant lock: three volume-up presses in a row open it.
                return true;
            }
            // The volume shortcut must not do anything while the strict lock runs.
            return false;
        }

        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) {
            // Volume up a set number of times (5 by default) locks at once.
            // The key still goes on, so the volume changes as usual.
            if (Strict.countLockPress(this, event)) {
                return false;
            }
        }

        if (!Prefs.b(this, "volumeShortcut", true)) {
            return false;
        }
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return false;
        }

        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        if (code == KeyEvent.KEYCODE_VOLUME_UP) {
            volumeUp = down;
        } else {
            volumeDown = down;
        }

        if (volumeUp && volumeDown) {
            if (comboRunnable == null) {
                comboRunnable = new Runnable() {
                    @Override
                    public void run() {
                        comboRunnable = null;
                        toggle();
                    }
                };
                handler.postDelayed(comboRunnable, COMBO_MS);
            }
        } else if (comboRunnable != null) {
            handler.removeCallbacks(comboRunnable);
            comboRunnable = null;
        }
        return false;
    }

    private void toggle() {
        Intent i = new Intent(this, LockService.class)
                .setAction(Prefs.locked(this) ? LockService.ACTION_UNLOCK : LockService.ACTION_LOCK);
        startForegroundService(i);
    }
}
