package com.mahmoud.touchlock;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * The black screen shown during the strict lock. It shows above the system
 * lock screen, so pressing power wakes the phone to pure black at the lowest
 * brightness. It pins itself (app pinning, after the user confirms) so the
 * notification shade, home and recents stay shut. If the user still gets out,
 * it comes straight back.
 */
public class StrictLockActivity extends Activity {

    static final String EXTRA_BIO = "askFingerprint";

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        askFingerprintIfAsked(intent);
    }

    private void askFingerprintIfAsked(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(EXTRA_BIO, false)) {
            return;
        }
        intent.removeExtra(EXTRA_BIO);
        if (!Strict.active(this) || !Strict.volumeMode(this)) {
            return;
        }
        Bio.ask(this, new Runnable() {
            @Override
            public void run() {
                Strict.unlockNow(StrictLockActivity.this);
            }
        }, new Runnable() {
            @Override
            public void run() {
            }
        });
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView label;
    private boolean receiverOn;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!Strict.active(StrictLockActivity.this)) {
                release();
                return;
            }
            updateLabel();
            notePinned();
            handler.postDelayed(this, 1000L);
        }
    };

    private final Runnable relaunch = new Runnable() {
        @Override
        public void run() {
            if (Strict.active(StrictLockActivity.this)) {
                Strict.launchActivity(StrictLockActivity.this);
            }
        }
    };

    private final BroadcastReceiver endReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            release();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(false);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);

        boolean dark = Prefs.b(this, Strict.K_DARK, true);
        if (dark) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.screenBrightness = 0f;
            getWindow().setAttributes(lp);
        }

        FrameLayout root = new FrameLayout(this) {
            @Override
            public boolean onInterceptTouchEvent(MotionEvent ev) {
                return true;
            }

            @Override
            public boolean onTouchEvent(MotionEvent event) {
                cornerTouch(event, getWidth());
                return true;
            }
        };
        root.setBackgroundColor(Color.BLACK);
        label = new TextView(this);
        label.setTextColor(0xFF6E6E6E);
        label.setTextSize(15);
        label.setGravity(Gravity.CENTER);
        label.setVisibility(dark ? View.GONE : View.VISIBLE);
        root.addView(label, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
        setContentView(root);
        hideBars();

        IntentFilter f = new IntentFilter(StrictService.ACTION_ENDED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(endReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(endReceiver, f);
        }
        receiverOn = true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        askFingerprintIfAsked(getIntent());
        handler.removeCallbacks(relaunch);
        if (!Strict.active(this)) {
            release();
            return;
        }
        hideBars();
        pin();
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    /**
     * App pinning (a normal Android feature, no special permission): while
     * pinned, the notification shade, home and recents don't open. Android
     * asks the user to confirm once per lock; if they say no, the lock goes
     * on without it.
     */
    private void pin() {
        if (!Prefs.b(this, Strict.K_PIN, true) || inLockTask()
                || Prefs.b(this, Strict.K_PIN_ASKED, false)) {
            return;
        }
        Prefs.setB(this, Strict.K_PIN_ASKED, true);
        pinReported = false;
        tellService(StrictService.ACTION_PIN_WAIT);
        // Ask a moment later, once the overlay is off and this screen is on top.
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || !Strict.active(StrictLockActivity.this)) {
                    return;
                }
                try {
                    startLockTask();
                } catch (Exception e) {
                    tellService(StrictService.ACTION_PIN_DONE);
                }
            }
        }, 400L);
    }

    private boolean pinReported;

    private final Runnable cornerHeld = new Runnable() {
        @Override
        public void run() {
            Strict.unlockNow(StrictLockActivity.this);
        }
    };

    /** Instant lock only: hold the top right corner 3 seconds to open. */
    private void cornerTouch(MotionEvent e, int width) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            float zone = 120 * getResources().getDisplayMetrics().density;
            if (Strict.volumeMode(this) && Unlock.on(this, Unlock.K_CORNER) && e.getX() >= width - zone && e.getY() <= zone * 1.4f) {
                handler.removeCallbacks(cornerHeld);
                handler.postDelayed(cornerHeld, 3000L);
            }
        } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL
                || a == MotionEvent.ACTION_POINTER_DOWN) {
            handler.removeCallbacks(cornerHeld);
        }
    }

    /** Once Android pinned this screen, remember it and bring the overlay back. */
    private void notePinned() {
        if (!pinReported && Prefs.b(this, Strict.K_PIN_ASKED, false) && inLockTask()) {
            pinReported = true;
            Prefs.setB(this, Strict.K_PIN_WORKED, true);
            tellService(StrictService.ACTION_PIN_DONE);
        }
    }

    private void tellService(String action) {
        try {
            startService(new Intent(this, StrictService.class).setAction(action));
        } catch (Exception ignored) {
        }
    }

    private boolean inLockTask() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        return am != null && am.getLockTaskModeState() != ActivityManager.LOCK_TASK_MODE_NONE;
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    @Override
    protected void onStop() {
        super.onStop();
        // The home key can still take the user out.
        // Come straight back while the lock runs (not when the screen just went off).
        if (!isFinishing() && Strict.active(this)) {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null && pm.isInteractive()) {
                handler.postDelayed(relaunch, 300L);
            }
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideBars();
            notePinned();
        }
    }

    @Override
    public void onBackPressed() {
        // Ignored on purpose while locked.
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_BACK
                || code == KeyEvent.KEYCODE_MENU
                || code == KeyEvent.KEYCODE_APP_SWITCH
                || code == KeyEvent.KEYCODE_SEARCH) {
            return true;
        }
        if (Strict.handleVolumeKey(this, event)) {
            // Instant lock: the key reaches us while this black screen is on
            // top and the screen is on.
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void updateLabel() {
        if (label.getVisibility() == View.VISIBLE) {
            label.setText(Strict.volumeMode(this)
                    ? "🔒 مقفول، " + Strict.unlockHint(this)
                    : "🔒 مقفول لحد " + Strict.clock(this, Strict.untilWall(this)));
        }
    }

    @SuppressWarnings("deprecation")
    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    private void release() {
        handler.removeCallbacks(cornerHeld);
        handler.removeCallbacks(tick);
        handler.removeCallbacks(relaunch);
        if (inLockTask()) {
            try {
                stopLockTask();
            } catch (Exception ignored) {
            }
        }
        if (!isFinishing()) {
            // Its own task is shown in recents (Samsung won't pin a task
            // hidden from recents), so take the whole task away when done.
            finishAndRemoveTask();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(tick);
        handler.removeCallbacks(relaunch);
        if (receiverOn) {
            try {
                unregisterReceiver(endReceiver);
            } catch (Exception ignored) {
            }
            receiverOn = false;
        }
        super.onDestroy();
    }
}
