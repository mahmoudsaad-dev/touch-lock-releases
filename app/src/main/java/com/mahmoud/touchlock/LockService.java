package com.mahmoud.touchlock;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.widget.Button;
import android.widget.LinearLayout;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

public class LockService extends Service {

    public static final String ACTION_LOCK = "com.mahmoud.touchlock.LOCK";
    public static final String ACTION_UNLOCK = "com.mahmoud.touchlock.UNLOCK";
    public static final String ACTION_TOGGLE = "com.mahmoud.touchlock.TOGGLE";
    public static final String EXTRA_TRIAL_SECONDS = "trial_seconds";
    public static final String EXTRA_PARTIAL = "partial";
    public static final long COUNTDOWN_MS = 3000L;
    public static final int ST_IDLE = 0, ST_COUNTDOWN = 1, ST_LOCKED = 2, ST_UNLOCKING = 3;
    private int state = ST_IDLE;
    private boolean partial;
    private LinearLayout countdownView;
    private TextView countdownNum;
    private long countdownStart;
    private int trialSeconds;
    public static final int NOTIF_ID = 41;
    public static final String CHANNEL = "lock";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private LockOverlayView overlay;
    private WindowManager.LayoutParams lp;
    private final Runnable autoUnlockRunnable = new Runnable() {
        @Override
        public void run() {
            unlock();
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        // Must post the notification before anything can return early: the service may have
        // been started with startForegroundService().
        try {
            startForeground(NOTIF_ID, buildNotification(Prefs.locked(this)));
        } catch (Exception ignored) {
        }
        if (action == null) {
            if (Prefs.locked(this) && state == ST_IDLE) {
                partial = Prefs.b(this, "partialActive", false);
                lockNow();
            } else if (state == ST_IDLE) {
                stopSelf();
                return START_NOT_STICKY;
            }
            return START_STICKY;
        }
        if (ACTION_UNLOCK.equals(action)) {
            if (state == ST_COUNTDOWN) {
                cancelCountdown();
            } else {
                unlock();
            }
        } else if (ACTION_TOGGLE.equals(action)) {
            if (state == ST_COUNTDOWN) {
                cancelCountdown();
            } else if (state == ST_LOCKED || Prefs.locked(this)) {
                unlock();
            } else if (Premium.allowLock(this)) {
                partial = false;
                startCountdown();
            } else if (state == ST_IDLE) {
                stopSelf();
            }
        } else {
            // ACTION_LOCK
            if (state == ST_IDLE && !Premium.allowLock(this)) {
                stopSelf();
                return START_NOT_STICKY;
            }
            if (state == ST_IDLE) {
                partial = intent.getBooleanExtra(EXTRA_PARTIAL, false);
                trialSeconds = intent.getIntExtra(EXTRA_TRIAL_SECONDS, 0);
                startCountdown();
            }
        }
        return START_STICKY;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void startCountdown() {
        if (state != ST_IDLE) {
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            Prefs.setLocked(this, false);
            stopSelf();
            return;
        }
        state = ST_COUNTDOWN;
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        countdownView = new LinearLayout(this);
        countdownView.setOrientation(LinearLayout.VERTICAL);
        countdownView.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF2141C2B);
        bg.setCornerRadius(dp(24));
        bg.setStroke(dp(1), 0x44FFFFFF);
        countdownView.setBackground(bg);
        countdownView.setPadding(dp(28), dp(18), dp(28), dp(20));
        TextView label = new TextView(this);
        label.setText("القفل هيبدأ بعد");
        label.setTextColor(0xFFB8C4DA);
        label.setTextSize(15);
        label.setGravity(Gravity.CENTER);
        countdownView.addView(label);
        countdownNum = new TextView(this);
        countdownNum.setText("3");
        countdownNum.setTextColor(Color.WHITE);
        countdownNum.setTextSize(72);
        countdownNum.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        countdownNum.setGravity(Gravity.CENTER);
        countdownView.addView(countdownNum);
        Button cancel = new Button(this);
        cancel.setText("إلغاء");
        cancel.setTextColor(Color.WHITE);
        cancel.setTextSize(20);
        cancel.setAllCaps(false);
        GradientDrawable cb = new GradientDrawable();
        cb.setColor(0xFFE5484D);
        cb.setCornerRadius(dp(16));
        cancel.setBackground(cb);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cancelCountdown();
            }
        });
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(190), dp(56));
        cp.topMargin = dp(6);
        countdownView.addView(cancel, cp);
        WindowManager.LayoutParams clp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        clp.gravity = Gravity.CENTER;
        try {
            wm.addView(countdownView, clp);
        } catch (Exception e) {
            countdownView = null;
            state = ST_IDLE;
            stopSelf();
            return;
        }
        updateNotification(false);
        countdownStart = SystemClock.elapsedRealtime();
        handler.post(tick);
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (state != ST_COUNTDOWN) {
                return;
            }
            long left = COUNTDOWN_MS - (SystemClock.elapsedRealtime() - countdownStart);
            if (left <= 0) {
                removeCountdown();
                lockNow();
                return;
            }
            int n = (int) ((left + 999) / 1000);
            if (countdownNum != null) {
                countdownNum.setText(String.valueOf(n));
            }
            handler.postDelayed(this, 80);
        }
    };

    private void removeCountdown() {
        handler.removeCallbacks(tick);
        if (countdownView != null) {
            try {
                wm.removeView(countdownView);
            } catch (Exception ignored) {
            }
            countdownView = null;
            countdownNum = null;
        }
    }

    private void cancelCountdown() {
        removeCountdown();
        state = ST_IDLE;
        trialSeconds = 0;
        stopForeground(true);
        stopSelf();
    }

    private void lockNow() {
        if (overlay != null) {
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            Prefs.setLocked(this, false);
            state = ST_IDLE;
            stopSelf();
            return;
        }
        Prefs.setLocked(this, true);
        Prefs.setB(this, "partialActive", partial);
        showOverlay();
        if (overlay == null) {
            state = ST_IDLE;
            return;
        }
        state = ST_LOCKED;
        updateNotification(true);
        vibrate();
        scheduleAutoUnlock();
    }

    private int[] areaPx() {
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        float l = Prefs.i(this, "aL", 0) / 10000f;
        float t = Prefs.i(this, "aT", 0) / 10000f;
        float r = Prefs.i(this, "aR", 10000) / 10000f;
        float b = Prefs.i(this, "aB", 10000) / 10000f;
        int min = dp(96);
        int x = Math.round(l * dm.widthPixels);
        int y = Math.round(t * dm.heightPixels);
        int w = Math.max(Math.min(min, dm.widthPixels), Math.round((r - l) * dm.widthPixels));
        int h = Math.max(Math.min(min, dm.heightPixels), Math.round((b - t) * dm.heightPixels));
        x = Math.max(0, Math.min(x, dm.widthPixels - w));
        y = Math.max(0, Math.min(y, dm.heightPixels - h));
        return new int[]{x, y, w, h};
    }

    private void showOverlay() {
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        boolean black = Prefs.b(this, "black", false);
        boolean corner = Prefs.b(this, "corner", true);
        boolean twoFinger = Prefs.b(this, "twoFinger", false);
        boolean blockKeys = Prefs.b(this, "blockKeys", true);

        int[] box = partial ? areaPx() : null;
        int cornerPx = dp(120);
        int insetPx = dp(44);
        if (partial) {
            insetPx = box[1] < dp(44) ? dp(44) - box[1] : 0;
            cornerPx = Math.max(dp(48), Math.min(dp(96), Math.min(box[2] / 2, box[3] - insetPx)));
            corner = true;
            blockKeys = false;
        }
        overlay = new LockOverlayView(this, new LockOverlayView.Listener() {
            @Override
            public void onUnlockRequested() {
                unlock();
            }
        }, corner, twoFinger, blockKeys, cornerPx, insetPx);
        // Partial lock windows don't take key focus, so the other ways only work full screen.
        overlay.setMethods(!partial, new LockOverlayView.Fingerprint() {
            @Override
            public void ask() {
                try {
                    startActivity(new Intent(LockService.this, UnlockActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
                } catch (Exception ignored) {
                }
            }
        });
        overlay.setBackgroundColor(black ? Color.BLACK : Color.TRANSPARENT);

        if (Prefs.b(this, "indicator", true) && !partial) {
            TextView badge = new TextView(this);
            badge.setText("🔒  الوضع مفعل");
            badge.setTextColor(Color.WHITE);
            badge.setTextSize(16);
            badge.setBackgroundColor(0x99000000);
            badge.setPadding(dp(18), dp(10), dp(18), dp(10));
            FrameLayout.LayoutParams badgeParams = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            badgeParams.topMargin = dp(36);
            overlay.addView(badge, badgeParams);
        }

        if (Prefs.b(this, "hint", true) && (!partial || box[2] >= dp(220))) {
            TextView hint = new TextView(this);
            hint.setText(partial ? "للفك: اضغط مطولاً ٣ ثواني على الركن العلوي الأيمن" : Unlock.hint(this));
            hint.setTextColor(0xCCFFFFFF);
            hint.setTextSize(13);
            hint.setBackgroundColor(0x66000000);
            hint.setPadding(dp(14), dp(8), dp(14), dp(8));
            FrameLayout.LayoutParams hintParams = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            hintParams.bottomMargin = dp(48);
            hintParams.leftMargin = dp(16);
            hintParams.rightMargin = dp(16);
            hint.setGravity(Gravity.CENTER);
            overlay.addView(hint, hintParams);
        }

        if (partial) {
            lp = new WindowManager.LayoutParams(box[2], box[3],
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                            | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT);
            lp.x = box[0];
            lp.y = box[1];
        } else {
            lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
        }
        lp.gravity = Gravity.TOP | Gravity.START;
        if (Prefs.b(this, "keepOn", true)) {
            lp.flags |= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        }
        if (black && !partial && Prefs.b(this, "lowBright", false)) {
            lp.screenBrightness = 0.01f;
        }
        try {
            wm.addView(overlay, lp);
        } catch (Exception e) {
            overlay = null;
            Prefs.setLocked(this, false);
            stopSelf();
        }
    }

    private void scheduleAutoUnlock() {
        handler.removeCallbacks(autoUnlockRunnable);
        if (trialSeconds > 0) {
            handler.postDelayed(autoUnlockRunnable, trialSeconds * 1000L);
            trialSeconds = 0;
            return;
        }
        int minutes = Prefs.i(this, "autoMinutes", 0);
        if (minutes > 0) {
            handler.postDelayed(autoUnlockRunnable, minutes * 60L * 1000L);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (partial && overlay != null && lp != null && state == ST_LOCKED) {
            int[] box = areaPx();
            lp.x = box[0];
            lp.y = box[1];
            lp.width = box[2];
            lp.height = box[3];
            try {
                wm.updateViewLayout(overlay, lp);
            } catch (Exception ignored) {
            }
        }
    }

    private void unlock() {
        state = ST_UNLOCKING;
        removeCountdown();
        handler.removeCallbacks(autoUnlockRunnable);
        if (overlay != null) {
            overlay.release();
            try {
                wm.removeView(overlay);
            } catch (Exception ignored) {
            }
            overlay = null;
        }
        Prefs.setLocked(this, false);
        Prefs.setB(this, "partialActive", false);
        state = ST_IDLE;
        vibrate();
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        removeCountdown();
        handler.removeCallbacks(autoUnlockRunnable);
        if (overlay != null) {
            try {
                wm.removeView(overlay);
            } catch (Exception ignored) {
            }
            overlay = null;
        }
        super.onDestroy();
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

    private Notification buildNotification(boolean locked) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "قفل اللمس",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        Intent unlockIntent = new Intent(this, LockService.class).setAction(ACTION_UNLOCK);
        PendingIntent unlockPi = PendingIntent.getService(this, 1, unlockIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(this, 2, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = new Notification.Builder(this, CHANNEL);
        b.setSmallIcon(R.drawable.ic_lock)
                .setContentTitle(locked ? "الوضع مفعل: الشاشة مقفولة" : state == ST_COUNTDOWN ? "القفل هيبدأ بعد ٣ ثواني" : "قفل اللمس")
                .setContentText(locked ? "دوس فك القفل عشان ترجع تلمس الشاشة" : state == ST_COUNTDOWN ? "دوس إلغاء لو مش عايز" : "اضغط للتحكم")
                .setOngoing(true)
                .setContentIntent(openPi);
        if (locked || state == ST_COUNTDOWN) {
            b.addAction(new Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_lock),
                    locked ? "فك القفل" : "إلغاء", unlockPi).build());
        }
        return b.build();
    }

    private void updateNotification(boolean locked) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        nm.notify(NOTIF_ID, buildNotification(locked));
    }
}
