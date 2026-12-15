package com.mahmoud.touchlock;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.Icon;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * Runs the strict lock: waits for the delay, then keeps the phone locked
 * until the time is up. Nothing the user taps can end it early.
 */
public class StrictService extends Service {

    public static final String ACTION_START = "com.mahmoud.touchlock.STRICT_START";
    public static final String ACTION_CANCEL = "com.mahmoud.touchlock.STRICT_CANCEL";
    public static final String ACTION_CHECK = "com.mahmoud.touchlock.STRICT_CHECK";
    public static final String ACTION_ENDED = "com.mahmoud.touchlock.STRICT_ENDED";
    /** The lock screen is about to ask Android to pin: step the overlay aside. */
    public static final String ACTION_PIN_WAIT = "com.mahmoud.touchlock.STRICT_PIN_WAIT";
    /** Pinning started (or the wait ran out): put the overlay back. */
    public static final String ACTION_PIN_DONE = "com.mahmoud.touchlock.STRICT_PIN_DONE";
    public static final int NOTIF_ID = 43;

    private static final int STATE_NONE = -1;
    private static final int STATE_PENDING = 0;
    private static final int STATE_ACTIVE = 1;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private LockOverlayView overlay;
    private boolean engaged;
    private boolean receiverOn;
    private int shownState = STATE_NONE;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            update();
            if (Strict.scheduled(StrictService.this)) {
                handler.postDelayed(this, 1000L);
            }
        }
    };

    private final Runnable pinWaitOver = new Runnable() {
        @Override
        public void run() {
            if (engaged && Strict.active(StrictService.this)) {
                showOverlay();
            }
        }
    };

    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            update();
            if (Intent.ACTION_SCREEN_ON.equals(intent.getAction()) && Strict.active(context)) {
                // Power was pressed (or something woke the screen): show our
                // black screen on top. It stays black at the lowest brightness
                // until the phone's own screen timeout turns it off.
                Strict.launchActivity(context);
            }
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_CANCEL.equals(action) && Strict.pending(this)) {
            // Cancelling is only possible before the lock has started.
            Strict.clear(this);
        }
        if (!Strict.scheduled(this)) {
            end();
            return START_NOT_STICKY;
        }
        if (ACTION_PIN_WAIT.equals(action) && engaged) {
            // Android's "pin this app?" question can end up under our black
            // overlay, where nobody sees it. Take the overlay off while it's
            // asked; the black lock screen is still there.
            removeOverlay();
            handler.removeCallbacks(pinWaitOver);
            handler.postDelayed(pinWaitOver, 60000L);
            return START_STICKY;
        }
        if (ACTION_PIN_DONE.equals(action) && engaged) {
            handler.removeCallbacks(pinWaitOver);
            pinWaitOver.run();
            return START_STICKY;
        }
        try {
            startForeground(NOTIF_ID, buildNotification(Strict.active(this)));
        } catch (Exception e) {
            // Android 12+ can refuse a foreground start from the background
            // (for example after the system restarted this service). The lock
            // itself still runs; only the notification is missing.
        }
        if (!receiverOn) {
            IntentFilter f = new IntentFilter();
            f.addAction(Intent.ACTION_SCREEN_ON);
            f.addAction(Intent.ACTION_SCREEN_OFF);
            f.addAction(Intent.ACTION_USER_PRESENT);
            registerReceiver(screenReceiver, f);
            receiverOn = true;
        }
        handler.removeCallbacks(tick);
        handler.post(tick);
        return START_STICKY;
    }

    private void update() {
        if (!Strict.scheduled(this)) {
            end();
            return;
        }
        if (Strict.pending(this)) {
            showState(STATE_PENDING);
            return;
        }
        if (Strict.autoTimeUp(this)) {
            Strict.unlockNow(this);
            return;
        }
        if (!engaged) {
            engage();
        }
        showState(STATE_ACTIVE);
    }

    private void engage() {
        engaged = true;
        showOverlay();
        Strict.launchActivity(this);
        vibrate();
    }

    private void end() {
        boolean wasEngaged = engaged;
        engaged = false;
        handler.removeCallbacks(tick);
        handler.removeCallbacks(pinWaitOver);
        removeOverlay();
        Strict.clear(this);
        sendBroadcast(new Intent(ACTION_ENDED).setPackage(getPackageName()));
        if (wasEngaged) {
            vibrate();
        }
        if (receiverOn) {
            try {
                unregisterReceiver(screenReceiver);
            } catch (Exception ignored) {
            }
            receiverOn = false;
        }
        shownState = STATE_NONE;
        stopForeground(true);
        stopSelf();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void showOverlay() {
        if (overlay != null || !Settings.canDrawOverlays(this)) {
            return;
        }
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        boolean dark = Prefs.b(this, Strict.K_DARK, true);
        // Timed lock: no way out. Instant lock: the 3-second hold on the top
        // right corner opens it, like the volume presses. System keys are swallowed.
        overlay = new LockOverlayView(this, new LockOverlayView.Listener() {
            @Override
            public void onUnlockRequested() {
                Strict.unlockNow(StrictService.this);
            }
        }, Strict.volumeMode(this) && Unlock.on(this, Unlock.K_CORNER),
                Strict.volumeMode(this) && Unlock.on(this, Unlock.K_TWO_FINGER), true, dp(120), dp(44));
        overlay.setMethods(Strict.volumeMode(this), new LockOverlayView.Fingerprint() {
            @Override
            public void ask() {
                Strict.launchActivity(StrictService.this, true);
            }
        });
        overlay.setBackgroundColor(Color.BLACK);
        if (!dark) {
            TextView label = new TextView(this);
            label.setText(Strict.volumeMode(this)
                    ? "🔒 مقفول، " + Strict.unlockHint(this)
                    : "🔒 مقفول لحد " + Strict.clock(this, Strict.untilWall(this)));
            label.setTextColor(0xFF6E6E6E);
            label.setTextSize(15);
            overlay.addView(label, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER));
        }
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                // Translucent on purpose: an opaque overlay would hide the black
                // screen below it from the system, and its brightness setting
                // (the one that keeps the screen dark) would be ignored.
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        try {
            wm.addView(overlay, lp);
        } catch (Exception e) {
            overlay = null;
        }
    }

    private void removeOverlay() {
        if (overlay == null) {
            return;
        }
        overlay.release();
        try {
            wm.removeView(overlay);
        } catch (Exception ignored) {
        }
        overlay = null;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(tick);
        removeOverlay();
        if (receiverOn) {
            try {
                unregisterReceiver(screenReceiver);
            } catch (Exception ignored) {
            }
            receiverOn = false;
        }
        super.onDestroy();
    }

    private void showState(int state) {
        if (state == shownState) {
            return;
        }
        shownState = state;
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        nm.notify(NOTIF_ID, buildNotification(state == STATE_ACTIVE));
    }

    private Notification buildNotification(boolean active) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel(LockService.CHANNEL, "قفل اللمس",
                NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);

        Notification.Builder b = new Notification.Builder(this, LockService.CHANNEL)
                .setSmallIcon(R.drawable.ic_lock)
                .setOngoing(true);
        if (active && Strict.volumeMode(this)) {
            return b.setContentTitle("الموبايل مقفول")
                    .setContentText(Strict.unlockHint(this))
                    .setShowWhen(false)
                    .build();
        }
        b.setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true);
        if (active) {
            b.setContentTitle("الموبايل مقفول")
                    .setContentText("هيتفتح الساعة " + Strict.clock(this, Strict.untilWall(this)))
                    .setWhen(Strict.untilWall(this));
        } else {
            Intent cancel = new Intent(this, StrictService.class).setAction(ACTION_CANCEL);
            PendingIntent cancelPi = PendingIntent.getService(this, 3, cancel,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            b.setContentTitle("القفل هيبدأ الساعة " + Strict.clock(this, Strict.startWall(this)))
                    .setContentText("ومش هيتفتح قبل " + Strict.clock(this, Strict.untilWall(this)))
                    .setWhen(Strict.startWall(this))
                    .addAction(new Notification.Action.Builder(
                            Icon.createWithResource(this, R.drawable.ic_lock), "إلغاء", cancelPi).build());
        }
        return b.build();
    }

    private void vibrate() {
        if (!Prefs.b(this, "vibrate", true)) {
            return;
        }
        Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) {
            return;
        }
        try {
            v.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE));
        } catch (Exception ignored) {
        }
    }
}
