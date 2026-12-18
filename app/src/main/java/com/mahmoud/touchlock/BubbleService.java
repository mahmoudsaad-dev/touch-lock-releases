package com.mahmoud.touchlock;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.Toast;

/**
 * Edge handle (semi-transparent pill with a lock). Tap it and a drawer opens with three
 * buttons side by side: lock with black screen, lock without, and the instant lock
 * (amber outline) that locks the phone right away and opens only with three
 * volume-up presses in a row. Drag the pill up/down and
 * it sticks to the nearest edge. Sizes never change; only the opacity does.
 */
public class BubbleService extends Service {

    public static final String ACTION_STOP = "com.mahmoud.touchlock.BUBBLE_STOP";
    public static final String ACTION_ALPHA = "com.mahmoud.touchlock.BUBBLE_ALPHA";

    private static final String CHANNEL = "bubble";
    private static final int NOTIF_ID = 42;
    private static final int PILL_W = 16;
    private static final int PILL_H = 84;
    private static final int TOUCH_W = 52;
    private static final int PAD_Y = 26;
    private static final int BTN = 38;
    private static final int GAP = 8;
    private static final long IDLE_MS = 3500L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private PillView pill;
    private WindowManager.LayoutParams pillLp;
    private View drawer;
    private WindowManager.LayoutParams drawerLp;
    private int screenW;
    private int screenH;
    private boolean rightSide = true;

    private final Runnable idle = new Runnable() {
        @Override
        public void run() {
            applyAlpha(false);
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private float alphaFrac() {
        int a = Prefs.i(this, "bubbleAlpha", 150);
        if (a < 40) {
            a = 40;
        }
        if (a > 255) {
            a = 255;
        }
        return a / 255f;
    }

    private void applyAlpha(boolean active) {
        if (pill != null) {
            pill.setAlpha(active ? alphaFrac() : alphaFrac() * 0.6f);
        }
        if (drawer != null) {
            drawer.setAlpha(alphaFrac());
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForegroundSafe();
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            Prefs.setB(this, "bubble", false);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!Settings.canDrawOverlays(this)) {
            Prefs.setB(this, "bubble", false);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (Premium.blocked(this)) {
            // Google Play build with no subscription: keep the setting, hide the button.
            stopSelf();
            return START_NOT_STICKY;
        }
        if (pill != null && !pill.isAttachedToWindow()) {
            // The system took the button off the screen: put it back.
            pill = null;
        }
        if (pill == null) {
            showPill();
        } else if (intent != null && ACTION_ALPHA.equals(intent.getAction())) {
            applyAlpha(true);
            handler.removeCallbacks(idle);
            handler.postDelayed(idle, IDLE_MS);
        }
        return START_STICKY;
    }

    private void startForegroundSafe() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(CHANNEL, "الزرار العائم",
                        NotificationManager.IMPORTANCE_MIN);
                ch.setShowBadge(false);
                nm.createNotificationChannel(ch);
            }
            Intent stop = new Intent(this, BubbleService.class).setAction(ACTION_STOP);
            PendingIntent stopPi = PendingIntent.getService(this, 11, stop,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Intent open = new Intent(this, MainActivity.class);
            PendingIntent openPi = PendingIntent.getActivity(this, 12, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = new Notification.Builder(this, CHANNEL);
            b.setSmallIcon(R.drawable.ic_lock)
                    .setContentTitle("الزرار العائم شغال")
                    .setContentText("دوس على العلامة في حافة الشاشة")
                    .setOngoing(true)
                    .setContentIntent(openPi)
                    .addAction(new Notification.Action.Builder(
                            Icon.createWithResource(this, R.drawable.ic_lock), "إخفاء", stopPi).build());
            startForeground(NOTIF_ID, b.build());
        } catch (Exception ignored) {
        }
    }

    /** Small semi-transparent pill with thin outline and a lock. */
    private class PillView extends View {
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ol = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        PillView(Context c) {
            super(c);
            bg.setColor(0xCC1E1E1E);
            ol.setStyle(Paint.Style.STROKE);
            ol.setStrokeWidth(dp(1));
            ol.setColor(0x99FFFFFF);
        }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth();
            float h = getHeight();
            float pw = dp(PILL_W);
            float top = (h - dp(PILL_H)) / 2f;
            float o = dp(1) / 2f;
            float ext = dp(20);
            if (rightSide) {
                r.set(w - pw + o, top + o, w + ext, top + dp(PILL_H) - o);
            } else {
                r.set(-ext, top + o, pw - o, top + dp(PILL_H) - o);
            }
            float cr = dp(12);
            cv.drawRoundRect(r, cr, cr, bg);
            cv.drawRoundRect(r, cr, cr, ol);
            float cx = rightSide ? w - pw / 2f : pw / 2f;
            LockGlyph.draw(cv, cx, h / 2f, dp(13), Color.WHITE);
        }
    }

    private void showPill() {
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        DisplayMetrics m = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        screenW = m.widthPixels;
        screenH = m.heightPixels;

        pill = new PillView(this);
        pill.setAlpha(alphaFrac());
        pill.setContentDescription("قفل اللمس");
        pillLp = new WindowManager.LayoutParams(
                dp(TOUCH_W), dp(PILL_H + 2 * PAD_Y),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        pillLp.gravity = Gravity.TOP | Gravity.START;
        pillLp.x = screenW - dp(TOUCH_W);
        pillLp.y = dp(260);
        pill.setOnTouchListener(new View.OnTouchListener() {
            float downX;
            float downY;
            int startY;
            boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        handler.removeCallbacks(idle);
                        applyAlpha(true);
                        downX = e.getRawX();
                        downY = e.getRawY();
                        startY = pillLp.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - downX;
                        float dy = e.getRawY() - downY;
                        if (!moved && (Math.abs(dx) > dp(16) || Math.abs(dy) > dp(16))) {
                            moved = true;
                            closeDrawer();
                        }
                        if (moved) {
                            int nx = (int) e.getRawX() - dp(TOUCH_W) / 2;
                            pillLp.x = Math.max(0, Math.min(screenW - dp(TOUCH_W), nx));
                            pillLp.y = Math.max(0, Math.min(screenH - dp(PILL_H + 2 * PAD_Y),
                                    startY + (int) dy));
                            update();
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) {
                            rightSide = pillLp.x + dp(TOUCH_W) / 2 >= screenW / 2;
                            pillLp.x = rightSide ? screenW - dp(TOUCH_W) : 0;
                            pill.invalidate();
                            update();
                        } else {
                            toggleDrawer();
                        }
                        handler.postDelayed(idle, IDLE_MS);
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        handler.postDelayed(idle, IDLE_MS);
                        return true;
                    default:
                        return false;
                }
            }
        });
        try {
            wm.addView(pill, pillLp);
            handler.postDelayed(idle, IDLE_MS);
            if (Build.VERSION.SDK_INT >= 29) {
                pill.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                    @Override
                    public void onLayoutChange(View v, int l, int t, int r, int bt,
                                               int ol, int ot, int or, int ob) {
                        java.util.List<android.graphics.Rect> ex = new java.util.ArrayList<>();
                        ex.add(new android.graphics.Rect(0, 0, r - l, bt - t));
                        v.setSystemGestureExclusionRects(ex);
                    }
                });
            }
        } catch (Exception ex) {
            // Keep the user's choice: the app brings the button back next time.
            pill = null;
            stopSelf();
        }
    }

    private void update() {
        try {
            wm.updateViewLayout(pill, pillLp);
        } catch (Exception ignored) {
        }
    }

    /** Small rounded-square button with a lock glyph. */
    private class LockButton extends View {
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        LockButton(Context c, boolean black) {
            this(c, black, false);
        }

        LockButton(Context c, boolean black, boolean instant) {
            super(c);
            bg.setColor(black ? 0xFF000000 : 0x40FFFFFF);
            st.setStyle(Paint.Style.STROKE);
            st.setColor(instant ? 0xFFFFB300 : 0xCCFFFFFF);
            st.setStrokeWidth(dp(instant ? 2 : 1));
            setContentDescription(instant ? "قفل فوري، بيتفتح بضغطات رفع الصوت"
                    : black ? "قفل مع شاشة سودا" : "قفل من غير شاشة سودا");
        }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth();
            float h = getHeight();
            float o = dp(1) / 2f;
            r.set(o, o, w - o, h - o);
            cv.drawRoundRect(r, dp(9), dp(9), bg);
            cv.drawRoundRect(r, dp(9), dp(9), st);
            LockGlyph.draw(cv, w / 2f, h / 2f, dp(18), Color.WHITE);
        }
    }

    /** Drawer container: any swipe on it closes the drawer. */
    private class DrawerBox extends LinearLayout {
        private float dx0;
        private float dy0;

        DrawerBox(Context c) {
            super(c);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dx0 = e.getRawX();
                    dy0 = e.getRawY();
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (Math.abs(e.getRawX() - dx0) > dp(18) || Math.abs(e.getRawY() - dy0) > dp(18)) {
                        closeDrawer();
                        return true;
                    }
                    break;
                default:
                    break;
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_MOVE
                    && (Math.abs(e.getRawX() - dx0) > dp(18) || Math.abs(e.getRawY() - dy0) > dp(18))) {
                closeDrawer();
            }
            return true;
        }
    }

    private void toggleDrawer() {
        if (drawer != null) {
            closeDrawer();
        } else {
            openDrawer();
        }
    }

    private void openDrawer() {
        LinearLayout box = new DrawerBox(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bgd = new GradientDrawable();
        bgd.setColor(0xCC1E1E1E);
        bgd.setCornerRadius(dp(14));
        bgd.setStroke(dp(1), 0x99FFFFFF);
        box.setBackground(bgd);
        box.setPadding(dp(6), dp(6), dp(6), dp(6));

        // Two choices: the black lock (opens with the volume presses or a
        // 3-second hold on the top right corner) and the see-through lock.
        LockButton b1 = new LockButton(this, true);
        LockButton b2 = new LockButton(this, false);
        b1.setContentDescription("قفل بشاشة سودا، بيتفتح بضغطات رفع الصوت أو بالضغط على الركن");
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(dp(BTN), dp(BTN));
        p1.rightMargin = dp(GAP);
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(dp(BTN), dp(BTN));
        box.addView(b1, p1);
        box.addView(b2, p2);
        b1.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeDrawer();
                lockInstant();
            }
        });
        b2.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeDrawer();
                lock(false);
            }
        });

        int w = dp(6) * 2 + dp(BTN) * 2 + dp(GAP);
        int h = dp(6) * 2 + dp(BTN);
        drawerLp = new WindowManager.LayoutParams(
                w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        drawerLp.gravity = Gravity.TOP | Gravity.START;
        drawerLp.x = rightSide ? Math.max(0, screenW - dp(PILL_W) - w - dp(6)) : dp(PILL_W) + dp(6);
        int cy = pillLp.y + dp(PILL_H + 2 * PAD_Y) / 2 - h / 2;
        drawerLp.y = Math.max(0, Math.min(screenH - h, cy));
        box.setAlpha(alphaFrac());
        box.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
                    closeDrawer();
                }
                return false;
            }
        });
        drawer = box;
        try {
            wm.addView(drawer, drawerLp);
        } catch (Exception ex) {
            drawer = null;
        }
    }

    private void closeDrawer() {
        if (drawer != null) {
            try {
                wm.removeView(drawer);
            } catch (Exception ignored) {
            }
            drawer = null;
        }
    }

    /** Starts the floating button again if the user turned it on and it isn't showing. */
    public static void ensure(Context c) {
        if (!Prefs.b(c, "bubble", false) || !Settings.canDrawOverlays(c) || Premium.blocked(c)) {
            return;
        }
        Intent i = new Intent(c, BubbleService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                c.startForegroundService(i);
            } else {
                c.startService(i);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // Swiping the app away from recents shouldn't take the button with it.
        super.onTaskRemoved(rootIntent);
        if (Prefs.b(this, "bubble", false)) {
            try {
                android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(Context.ALARM_SERVICE);
                PendingIntent pi = PendingIntent.getForegroundService(this, 13,
                        new Intent(this, BubbleService.class),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                if (am != null) {
                    am.set(android.app.AlarmManager.ELAPSED_REALTIME,
                            android.os.SystemClock.elapsedRealtime() + 1500L, pi);
                }
            } catch (Exception ignored) {
            }
        }
    }

    private void lock(boolean black) {
        Prefs.setB(this, "black", black);
        Toast.makeText(this, black ? "قفل مع شاشة سودا" : "قفل من غير شاشة سودا",
                Toast.LENGTH_SHORT).show();
        Intent i = new Intent(this, LockService.class).setAction(LockService.ACTION_LOCK);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(i);
            } else {
                startService(i);
            }
        } catch (Exception ignored) {
        }
    }

    /** Locks right away with no end time; only three volume-up presses open it. */
    private void lockInstant() {
        if (Strict.scheduled(this)) {
            Toast.makeText(this, "فيه قفل بالشروط شغال بالفعل", Toast.LENGTH_SHORT).show();
            return;
        }
        if (Strict.pinNeedsSetup(this)) {
            // Ask in the app before locking, so the user can turn pinning on.
            try {
                startActivity(new Intent(this, SettingsActivity.class)
                        .putExtra(SettingsActivity.EXTRA_CAT, "strict")
                        .putExtra(StrictPage.EXTRA_ASK_INSTANT, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
                return;
            } catch (Exception ignored) {
            }
        }
        Toast.makeText(this, "مقفول. " + Strict.unlockHint(this), Toast.LENGTH_LONG).show();
        Strict.lockNowUntilVolume(this);
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(idle);
        closeDrawer();
        if (pill != null && wm != null) {
            try {
                wm.removeView(pill);
            } catch (Exception ignored) {
            }
            pill = null;
        }
        super.onDestroy();
    }
}
