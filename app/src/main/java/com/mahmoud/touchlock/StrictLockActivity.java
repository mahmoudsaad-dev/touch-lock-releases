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
 * brightness. With Device Owner it also pins itself (lock task mode): no home,
 * no recents, no notifications, no power menu until the time is up.
 */
public class StrictLockActivity extends Activity {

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
        handler.removeCallbacks(relaunch);
        if (!Strict.active(this)) {
            release();
            return;
        }
        hideBars();
        if (Strict.isOwner(this) && !inLockTask()) {
            Strict.preparePolicies(this);
            try {
                startLockTask();
            } catch (Exception ignored) {
            }
        }
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    @Override
    protected void onStop() {
        super.onStop();
        // Without Device Owner, the home key can still take the user out.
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
            // Instant lock with the accessibility service off: the key reaches
            // us only while this black screen is on top and the screen is on.
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void updateLabel() {
        if (label.getVisibility() == View.VISIBLE) {
            label.setText(Strict.volumeMode(this)
                    ? "🔒 مقفول، دوس رفع الصوت ٣ مرات ورا بعض عشان تفتح"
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

    private boolean inLockTask() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        return am != null && am.getLockTaskModeState() != ActivityManager.LOCK_TASK_MODE_NONE;
    }

    private void release() {
        handler.removeCallbacks(tick);
        handler.removeCallbacks(relaunch);
        if (inLockTask()) {
            try {
                stopLockTask();
            } catch (Exception ignored) {
            }
        }
        if (!isFinishing()) {
            finish();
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
