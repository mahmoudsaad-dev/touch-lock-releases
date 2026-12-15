package com.mahmoud.touchlock;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Two jobs only: read the volume keys for the lock shortcut, and swallow
 * back / recents while the screen is locked. It never reads screen content.
 */
public class LockAccessibilityService extends AccessibilityService {

    private static final long COMBO_MS = 1500L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean volumeUp;
    private boolean volumeDown;
    private Runnable comboRunnable;

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        boolean locked = Prefs.locked(this);

        if (locked && Prefs.b(this, "blockKeys", true)
                && (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_APP_SWITCH)) {
            return true;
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
