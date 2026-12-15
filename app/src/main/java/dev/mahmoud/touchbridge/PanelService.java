package dev.mahmoud.touchbridge;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.AudioManager;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * The control panel for a broken part of the screen.
 *
 * It mirrors one marked region at exactly the size of that region, sends the touches the user
 * makes on that mirror into the real region, and fails closed: nothing is sent while the picture
 * is stale or black. Every button sits outside the mirror so it never covers what is being seen.
 */
public class PanelService extends Service {

    public static final String ACTION_START = "dev.mahmoud.touchbridge.PANEL_START";
    public static final String ACTION_STOP = "dev.mahmoud.touchbridge.PANEL_STOP";
    public static final String ACTION_TOGGLE = "dev.mahmoud.touchbridge.PANEL_TOGGLE";
    public static final String EXTRA_CODE = "code";
    public static final String EXTRA_DATA = "data";

    private static final int NOTIF_ID = 51;
    private static final String CHANNEL = "panel";
    private static final float SCALE = 0.6f;
    private static final long FRAME_MS = 50L;
    private static final long STALE_MS = 1200L;

    private static volatile PanelService instance;

    private final Handler h = new Handler(Looper.getMainLooper());

    private WindowManager wm;
    private FrameLayout panel;
    private WindowManager.LayoutParams panelLp;
    private LinearLayout content;
    private LinearLayout mainRow;
    private LinearLayout sideStrip;
    private LinearLayout bottomStrip;
    private LinearLayout topBar;
    private LinearLayout padRow;
    private LinearLayout quickRow;
    private MirrorView mirror;
    private TextView chip;
    private TextView dbg;
    private TextView macroBtn;
    private PillView pill;
    private WindowManager.LayoutParams pillLp;
    private boolean rightSide = true;
    private int screenW, screenH;
    private boolean panelShown = true;
    /** The user collapsed the panel with ✕: app switches must not bring it back. */
    private boolean userCollapsed;

    private static final int PILL_W = 16;
    private static final int PILL_H = 84;
    private static final int TOUCH_W = 52;
    private static final int PAD_Y = 26;
    private static final long IDLE_MS = 3500L;

    private final Runnable idle = new Runnable() {
        @Override
        public void run() {
            applyPillAlpha(false);
        }
    };

    private View shieldView;
    private WindowManager.LayoutParams shieldLp;
    private View rescueView;
    private WindowManager.LayoutParams rescueLp;

    private boolean recording;
    private final ArrayList<Macros.Step> macroSteps = new ArrayList<Macros.Step>();
    private long lastTapAt;

    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private Bitmap frame;
    private Bitmap spare;
    private int vw, vh, rows, srcX0, srcX1;
    private float scaleX = 1f;
    private long lastFrame, lastGood, frames, fpsWindowAt, fpsFrames, dbgAt;
    private int fps;
    private boolean blank;
    private String state = "لسه";

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        panelShown = Prefs.b(this, "panelShown", true);
        userCollapsed = Prefs.b(this, "collapsed", false);
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // nothing on the start path is allowed to take the whole app down
        try {
            return handleStart(intent, flags, startId);
        } catch (Throwable e) {
            CrashLog.record(this, e);
            try {
                say("حصل خطأ. افتح التطبيق وابعت تقرير الأعطال.");
            } catch (Throwable ignored) {
            }
            return START_NOT_STICKY;
        }
    }

    private int handleStart(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        boolean hasProjection = intent != null && intent.hasExtra(EXTRA_DATA);
        CrashLog.mark(this, "svc.onStartCommand action=" + action + " hasProjection=" + hasProjection);
        Notification n;
        try {
            n = buildNotification();
        } catch (Throwable e) {
            CrashLog.record(this, e);
            n = null;
        }
        try {
            if (n == null) {
                throw new IllegalStateException("notification could not be built");
            }
            if (hasProjection && Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            } else {
                startForeground(NOTIF_ID, n);
            }
            CrashLog.mark(this, "svc.startForeground ok");
        } catch (Exception e) {
            CrashLog.record(this, e);
            stopSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_STOP.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_TOGGLE.equals(action)) {
            setPanelShown(!panelShown);
            return START_STICKY;
        }

        Prefs.setB(this, "panelOn", true);
        if (hasProjection && projection == null) {
            startProjection(intent.getIntExtra(EXTRA_CODE, 0),
                    (Intent) intent.getParcelableExtra(EXTRA_DATA));
        } else if (projection == null) {
            state = "من غير تصوير";
        }
        try {
            if (panel == null) {
                CrashLog.mark(this, "svc.buildPanel start");
                buildPanel();
                CrashLog.mark(this, "svc.buildPanel ok");
            } else {
                layoutPanel();
            }
        } catch (Exception e) {
            state = "خطأ بناء اللوحة";
            CrashLog.record(this, e);
            say("حصل خطأ في بناء اللوحة. افتح التطبيق وابعت تقرير الأعطال.");
            return START_NOT_STICKY;
        }
        setPanelShown(panelShown);
        CrashLog.mark(this, "svc.panelShown=" + panelShown);
        if (Prefs.b(this, "shield", false)) {
            showShield();
        }
        return START_STICKY;
    }

    static void onForeground(String pkg) {
        PanelService s = instance;
        if (s != null) {
            s.applyRule(pkg);
        }
    }

    private void applyRule(String pkg) {
        if (userCollapsed) {
            return;
        }
        String rules = Prefs.s(this, "appRules", "");
        int v = -1;
        for (String part : rules.split(";")) {
            if (part.isEmpty()) {
                continue;
            }
            String[] f = part.split("=");
            if (f.length == 2 && f[0].equals(pkg)) {
                try {
                    v = Integer.parseInt(f[1]);
                } catch (Exception ignored) {
                }
            }
        }
        if (v >= 0) {
            setPanelShown(v == 1);
        } else {
            setPanelShown(Prefs.b(this, "panelDefault", true));
        }
    }

    // ---------------------------------------------------------------- region + panel window

    private Regions.R region() {
        Regions.R r = Regions.selected(this);
        if (r == null) {
            r = new Regions.R();
            r.name = "كل الشاشة";
            r.l = 0f;
            r.t = 0f;
            r.r = 1f;
            r.b = 1f;
        }
        return r;
    }

    private void buildPanel() {
        mirror = new MirrorView(this);
        mirror.setLayerType(View.LAYER_TYPE_SOFTWARE, null);

        panel = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF20B1220);
        bg.setCornerRadius(dp(8));
        bg.setStroke(dp(1), 0x77FFFFFF);
        panel.setBackground(bg);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        panel.addView(content, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        // top strip: the handle you drag the panel by
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(0xCC0F1829);
        topBar.setOnTouchListener(dragListener());
        content.addView(topBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(28)));

        // mirror sits alone in its row, next to the side strip when there is room
        mainRow = new LinearLayout(this);
        mainRow.setOrientation(LinearLayout.HORIZONTAL);
        content.addView(mainRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        sideStrip = new LinearLayout(this);
        sideStrip.setOrientation(LinearLayout.VERTICAL);
        sideStrip.setBackgroundColor(0xCC0F1829);

        bottomStrip = new LinearLayout(this);
        bottomStrip.setOrientation(LinearLayout.HORIZONTAL);
        bottomStrip.setBackgroundColor(0xCC0F1829);

        // cursor pad: arrows move the cursor, the dot fires
        padRow = new LinearLayout(this);
        padRow.setOrientation(LinearLayout.HORIZONTAL);
        padRow.setBackgroundColor(0x99000000);
        padRow.addView(padBtn("◀", -1, 0));
        padRow.addView(padBtn("▲", 0, -1));
        padRow.addView(padBtn("▼", 0, 1));
        padRow.addView(padBtn("▶", 1, 0));
        padRow.addView(padBtn("●", 2, 0));
        padRow.setVisibility(Prefs.b(this, "cursorMode", false) ? View.VISIBLE : View.GONE);
        content.addView(padRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(30)));

        content.addView(bottomStrip, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(30)));

        quickRow = new LinearLayout(this);
        quickRow.setOrientation(LinearLayout.HORIZONTAL);
        quickRow.setBackgroundColor(0xCC0F1829);
        content.addView(quickRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(34)));

        buildTopBar();
        buildQuickRow();

        refreshRegion();
        applyAlpha();
        updateMacroBtn();
    }

    private void buildTopBar() {
        topBar.removeAllViews();

        TextView grip = new TextView(this);
        grip.setText("≡");
        grip.setTextSize(16);
        grip.setTextColor(0xFFEAF1FB);
        grip.setGravity(Gravity.CENTER);
        grip.setPadding(dp(8), 0, dp(8), 0);
        grip.setOnTouchListener(dragListener());
        topBar.addView(grip, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT));

        chip = new TextView(this);
        chip.setTextSize(11);
        chip.setTextColor(0xFFFFFFFF);
        chip.setTypeface(Typeface.DEFAULT_BOLD);
        chip.setPadding(dp(6), 0, dp(6), 0);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Regions.cycle(PanelService.this);
                refreshRegion();
            }
        });
        topBar.addView(chip, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT));

        dbg = new TextView(this);
        dbg.setTextSize(9);
        dbg.setTextColor(0xFF9FE3B0);
        dbg.setTypeface(Typeface.MONOSPACE);
        dbg.setText("…");
        dbg.setPadding(dp(4), 0, dp(4), 0);
        dbg.setOnTouchListener(dragListener());
        dbg.setVisibility(Prefs.b(this, "debug", true) ? View.VISIBLE : View.GONE);
        topBar.addView(dbg, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f));

        TextView close = new TextView(this);
        close.setText("✕");
        close.setTextSize(14);
        close.setTextColor(0xFFFFB4B4);
        close.setGravity(Gravity.CENTER);
        close.setPadding(dp(10), 0, dp(10), 0);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                collapse();
            }
        });
        topBar.addView(close, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT));
    }

    private void buildQuickRow() {
        quickRow.removeAllViews();
        quickRow.addView(qbtn("رجوع", new Runnable() {
            public void run() {
                act(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);
            }
        }));
        quickRow.addView(qbtn("رئيسية", new Runnable() {
            public void run() {
                act(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);
            }
        }));
        quickRow.addView(qbtn("أخيرة", new Runnable() {
            public void run() {
                act(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS);
            }
        }));
        quickRow.addView(qbtn("إشعار", new Runnable() {
            public void run() {
                act(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS);
            }
        }));
        quickRow.addView(qbtn("−", new Runnable() {
            public void run() {
                volume(false);
            }
        }));
        quickRow.addView(qbtn("+", new Runnable() {
            public void run() {
                volume(true);
            }
        }));
        quickRow.addView(qbtn("قفل", new Runnable() {
            public void run() {
                if (Build.VERSION.SDK_INT >= 28) {
                    act(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN);
                } else {
                    toast("القفل محتاج أندرويد ٩ أو أحدث");
                }
            }
        }));
    }

    /** Fills the tool strip: on the side when it fits, otherwise as a row under the mirror. */
    private void arrange() {
        if (sideStrip == null || bottomStrip == null || mainRow == null) {
            return;
        }
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        int W = dm.widthPixels;
        Regions.R r = region();
        boolean side = r.widthPx(W) + dp(46) <= W;

        mainRow.removeAllViews();
        bottomStrip.removeAllViews();

        // A brand new strip every time: the old one is still inside its old scroll container,
        // and Android refuses to put a view that already has a parent into another one.
        sideStrip = new LinearLayout(this);
        sideStrip.setOrientation(LinearLayout.VERTICAL);
        sideStrip.setBackgroundColor(0xCC0F1829);

        if (side) {
            ScrollView sc = new ScrollView(this);
            sc.setVerticalScrollBarEnabled(false);
            sc.setBackgroundColor(0xCC0F1829);
            sc.addView(sideStrip);
            mainRow.addView(sc, new LinearLayout.LayoutParams(
                    dp(46), LinearLayout.LayoutParams.MATCH_PARENT));
        }
        mainRow.addView(mirror, new LinearLayout.LayoutParams(
                mirror.getLayoutParams() != null
                        ? mirror.getLayoutParams().width
                        : LinearLayout.LayoutParams.WRAP_CONTENT,
                mirror.getLayoutParams() != null
                        ? mirror.getLayoutParams().height
                        : LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout target = side ? sideStrip : bottomStrip;
        boolean vertical = side;
        addTool(target, vertical, "مؤشر", new Runnable() {
            public void run() {
                toggleCursor();
            }
        });
        macroBtn = addTool(target, vertical, "● تسجيل", new Runnable() {
            public void run() {
                toggleRecord();
            }
        });
        addTool(target, vertical, "▶ تشغيل", new Runnable() {
            public void run() {
                playMacro();
            }
        });
        addTool(target, vertical, "درع", new Runnable() {
            public void run() {
                toggleShield();
            }
        });
        addTool(target, vertical, "إنقاذ", new Runnable() {
            public void run() {
                toggleRescue();
            }
        });
        addTool(target, vertical, "شفافية", new Runnable() {
            public void run() {
                cycleAlpha();
            }
        });
        bottomStrip.setVisibility(side ? View.GONE : View.VISIBLE);
        updateMacroBtn();
    }

    private TextView addTool(LinearLayout parent, boolean vertical, String text, final Runnable r) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(9);
        t.setTextColor(0xFFDCE6F5);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                r.run();
            }
        });
        if (vertical) {
            t.setPadding(dp(2), dp(7), dp(2), dp(7));
            t.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        } else {
            t.setLayoutParams(new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        }
        parent.addView(t);
        return t;
    }

    private TextView padBtn(String text, final int dx, final int dy) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(12);
        t.setTextColor(0xFFEAF1FB);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mirror == null) {
                    return;
                }
                if (dx == 2) {
                    mirror.fireAtCursor(60L);
                    return;
                }
                if (mirror.cursorX < 0) {
                    mirror.cursorX = mirror.getWidth() / 2f;
                    mirror.cursorY = mirror.getHeight() / 2f;
                }
                mirror.cursorX = Math.max(0, Math.min(mirror.getWidth(), mirror.cursorX + dx * dp(6)));
                mirror.cursorY = Math.max(0, Math.min(mirror.getHeight(), mirror.cursorY + dy * dp(6)));
                mirror.invalidate();
            }
        });
        t.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        return t;
    }

    private TextView qbtn(String text, final Runnable r) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(11);
        t.setTextColor(0xFFEAF1FB);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                r.run();
            }
        });
        t.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        return t;
    }

    /** Drag by the top strip: the whole panel follows the finger. */
    private View.OnTouchListener dragListener() {
        return new View.OnTouchListener() {
            private float sx, sy;
            private int ox, oy;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (panelLp == null || panel == null) {
                    return false;
                }
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX();
                        sy = e.getRawY();
                        ox = panelLp.x;
                        oy = panelLp.y;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        panelLp.x = ox + Math.round(e.getRawX() - sx);
                        panelLp.y = oy + Math.round(e.getRawY() - sy);
                        clamp();
                        try {
                            wmUpdate(panel, panelLp);
                        } catch (Exception ignored) {
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        Prefs.setI(PanelService.this, "pX", panelLp.x);
                        Prefs.setI(PanelService.this, "pY", panelLp.y);
                        return true;
                }
                return false;
            }
        };
    }

    private void act(int action) {
        if (!TouchInjector.global(action)) {
            toast("فعّل خدمة إمكانية الوصول الأول");
        }
    }

    private void volume(boolean up) {
        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    up ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI);
        } catch (Exception ignored) {
        }
    }

    private void cycleAlpha() {
        int[] steps = {255, 230, 205, 180, 155};
        int cur = Prefs.i(this, "pAlpha", 255);
        int next = steps[0];
        for (int i = 0; i < steps.length; i++) {
            if (steps[i] == cur) {
                next = steps[(i + 1) % steps.length];
                break;
            }
        }
        Prefs.setI(this, "pAlpha", next);
        applyAlpha();
        toast("شفافية " + Math.round(next * 100f / 255f) + "%");
    }

    private void applyAlpha() {
        if (panel != null) {
            panel.setAlpha(Prefs.i(this, "pAlpha", 255) / 255f);
        }
    }

    private void refreshRegion() {
        Regions.R r = region();
        if (chip != null) {
            chip.setText(r.name + "  ⇄");
        }
        arrange();
        layoutPanel();
        if (panel != null) {
            try {
                wmUpdate(panel, panelLp);
            } catch (Exception ignored) {
            }
        }
        if (mirror != null) {
            mirror.cursorX = -1;
            mirror.cursorY = -1;
            mirror.invalidate();
        }
    }

    /** Keeps a slice of the panel on screen so it can always be grabbed back. */
    private void clamp() {
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        int W = dm.widthPixels;
        int H = dm.heightPixels;
        if (panelLp.width > W) {
            panelLp.width = W;
        }
        if (panelLp.height > H) {
            panelLp.height = H;
        }
        panelLp.x = Math.max(dp(64) - panelLp.width, Math.min(panelLp.x, W - dp(64)));
        panelLp.y = Math.max(0, Math.min(panelLp.y, H - dp(64)));
    }

    /**
     * The mirror is exactly the marked rectangle: same width, same height. Every button lives
     * outside it, in the strip or in the rows above and below.
     */
    private void layoutPanel() {
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        int W = dm.widthPixels;
        int H = dm.heightPixels;
        Regions.R r = region();

        int stripW = dp(46);
        int topH = dp(28);
        int padH = Prefs.b(this, "cursorMode", false) ? dp(30) : 0;
        int botH = dp(30);
        int quickH = dp(34);

        int rw = r.widthPx(W);
        int rh = r.heightPx(H);
        boolean side = rw + stripW <= W;
        int chrome = topH + quickH + padH + (side ? 0 : botH);

        if (rw > W) {
            rw = W;
        }
        if (rh + chrome > H) {
            rh = Math.max(dp(50), H - chrome);
        }

        int panelW = Math.min(W, rw + (side ? stripW : 0));
        int panelH = Math.min(H, rh + chrome);

        if (mirror != null) {
            mirror.setLayoutParams(new LinearLayout.LayoutParams(rw, rh));
        }
        if (topBar != null) {
            topBar.setLayoutParams(new LinearLayout.LayoutParams(panelW, topH));
        }
        if (mainRow != null) {
            mainRow.setLayoutParams(new LinearLayout.LayoutParams(panelW, rh));
        }
        if (padRow != null) {
            padRow.setLayoutParams(new LinearLayout.LayoutParams(panelW, dp(30)));
            padRow.setVisibility(padH > 0 ? View.VISIBLE : View.GONE);
        }
        if (bottomStrip != null) {
            bottomStrip.setLayoutParams(new LinearLayout.LayoutParams(panelW, botH));
        }
        if (quickRow != null) {
            quickRow.setLayoutParams(new LinearLayout.LayoutParams(panelW, quickH));
        }

        int x = Prefs.i(this, "pX", Integer.MIN_VALUE);
        int y = Prefs.i(this, "pY", Integer.MIN_VALUE);
        if (x == Integer.MIN_VALUE || x < -panelW) {
            x = Math.max(0, Math.min(W - panelW, Math.round(r.l * W)));
        }
        if (y == Integer.MIN_VALUE || y < 0) {
            int regTop = Math.round(r.t * H);
            y = regTop - panelH - dp(6);
            if (y < dp(20)) {
                y = Math.round(r.b * H) + dp(6);
            }
            if (y + panelH > H) {
                y = Math.max(0, H - panelH);
            }
        }

        panelLp = new WindowManager.LayoutParams(panelW, panelH,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        panelLp.gravity = Gravity.TOP | Gravity.START;
        panelLp.x = x;
        panelLp.y = y;
        if (!panelShown) {
            panelLp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }
        clamp();
    }

    private void collapse() {
        userCollapsed = true;
        Prefs.setB(this, "collapsed", true);
        setPanelShown(false);
    }

    private void expand() {
        userCollapsed = false;
        Prefs.setB(this, "collapsed", false);
        setPanelShown(true);
    }

    private void setPanelShown(boolean show) {
        panelShown = show;
        Prefs.setB(this, "panelShown", show);
        if (panel != null) {
            if (show) {
                panelLp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
                panel.setVisibility(View.VISIBLE);
                try {
                    if (panel.getParent() == null) {
                        wmAdd(panel, panelLp);
                    } else {
                        wmUpdate(panel, panelLp);
                    }
                } catch (Exception ignored) {
                }
                hidePill();
            } else {
                // Hide the window instead of tearing it down: removing and re-adding it is what
                // made the mirror blink off and come back. It must stop eating touches too.
                panel.setVisibility(View.GONE);
                panelLp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                try {
                    if (panel.getParent() != null) {
                        wmUpdate(panel, panelLp);
                    }
                } catch (Exception ignored) {
                }
                showPill();
            }
        }
        updateNotification();
    }

    // ---------------------------------------------------------------- floating button

    private float pillAlphaFrac() {
        int a = Prefs.i(this, "pillAlpha", 150);
        if (a < 40) {
            a = 40;
        }
        if (a > 255) {
            a = 255;
        }
        return a / 255f;
    }

    private void applyPillAlpha(boolean active) {
        if (pill != null) {
            pill.setAlpha(active ? pillAlphaFrac() : pillAlphaFrac() * 0.6f);
        }
    }

    /** The pill on the screen edge, the same one the other app uses for locking. */
    private void showPill() {
        if (pill != null) {
            return;
        }
        DisplayMetrics m = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        screenW = m.widthPixels;
        screenH = m.heightPixels;

        pill = new PillView(this);
        pill.setAlpha(pillAlphaFrac());
        pill.setContentDescription("بريدج اللمس");
        pillLp = new WindowManager.LayoutParams(
                dp(TOUCH_W), dp(PILL_H + 2 * PAD_Y),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        pillLp.gravity = Gravity.TOP | Gravity.START;
        rightSide = Prefs.b(this, "pillRight", true);
        pillLp.x = rightSide ? screenW - dp(TOUCH_W) : 0;
        pillLp.y = Math.max(0, Math.min(screenH - dp(PILL_H + 2 * PAD_Y),
                Prefs.i(this, "pillY", dp(260))));

        pill.setOnTouchListener(new View.OnTouchListener() {
            float downX;
            float downY;
            int startY;
            boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        h.removeCallbacks(idle);
                        applyPillAlpha(true);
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
                        }
                        if (moved) {
                            int nx = (int) e.getRawX() - dp(TOUCH_W) / 2;
                            pillLp.x = Math.max(0, Math.min(screenW - dp(TOUCH_W), nx));
                            pillLp.y = Math.max(0, Math.min(screenH - dp(PILL_H + 2 * PAD_Y),
                                    startY + (int) dy));
                            updatePill();
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) {
                            rightSide = pillLp.x + dp(TOUCH_W) / 2 >= screenW / 2;
                            pillLp.x = rightSide ? screenW - dp(TOUCH_W) : 0;
                            pill.invalidate();
                            updatePill();
                            Prefs.setB(PanelService.this, "pillRight", rightSide);
                            Prefs.setI(PanelService.this, "pillY", pillLp.y);
                        } else {
                            expand();
                        }
                        h.postDelayed(idle, IDLE_MS);
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        h.postDelayed(idle, IDLE_MS);
                        return true;
                    default:
                        return false;
                }
            }
        });
        try {
            wmAdd(pill, pillLp);
            h.postDelayed(idle, IDLE_MS);
            if (Build.VERSION.SDK_INT >= 29) {
                pill.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                    @Override
                    public void onLayoutChange(View v, int l, int t, int r, int bt,
                                               int ol, int ot, int or, int ob) {
                        java.util.List<Rect> ex = new java.util.ArrayList<Rect>();
                        ex.add(new Rect(0, 0, r - l, bt - t));
                        v.setSystemGestureExclusionRects(ex);
                    }
                });
            }
        } catch (Exception ex) {
            pill = null;
        }
    }

    private void updatePill() {
        try {
            if (pill != null) {
                wmUpdate(pill, pillLp);
            }
        } catch (Exception ignored) {
        }
    }

    private void hidePill() {
        h.removeCallbacks(idle);
        if (pill == null) {
            return;
        }
        try {
            wmRemove(pill);
        } catch (Exception ignored) {
        }
        pill = null;
    }

    /** Semi-transparent pill with a thin outline and the mirror glyph. */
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
            MirrorGlyph.draw(cv, cx, h / 2f, dp(13), 0xFFFFFFFF);
        }
    }

    private void toggleCursor() {
        boolean on = !Prefs.b(this, "cursorMode", false);
        Prefs.setB(this, "cursorMode", on);
        if (mirror != null) {
            mirror.cursorMode = on;
            mirror.cursorX = -1;
            mirror.cursorY = -1;
            mirror.invalidate();
        }
        refreshRegion();
        toast(on ? "وضع المؤشر: اسحب تحرك المؤشر، والسهام تحركه بالضبط" : "وضع اللمس المباشر");
    }

    private void updateMacroBtn() {
        if (macroBtn != null) {
            macroBtn.setText(recording ? "■ وقف" : "● تسجيل");
            macroBtn.setTextColor(recording ? 0xFFFF9A9A : 0xFFDCE6F5);
        }
    }

    private void toggleRecord() {
        if (recording) {
            recording = false;
            updateMacroBtn();
            int n = macroSteps.size();
            toast(n == 0 ? "مفيش لمسات اتسجلت" : "خلص التسجيل: " + n + " لمسة");
            return;
        }
        macroSteps.clear();
        lastTapAt = 0L;
        recording = true;
        updateMacroBtn();
        toast("بسجّل. المس على الصورة بالترتيب، وبعدين اضغط وقف");
    }

    private void recordTap(float x, float y) {
        if (mirror == null || mirror.getWidth() <= 0) {
            return;
        }
        if (macroSteps.size() >= 10) {
            recording = false;
            updateMacroBtn();
            toast("وقف التسجيل: أقصى عدد ١٠ لمسات");
            return;
        }
        long now = SystemClock.elapsedRealtime();
        long delay = lastTapAt == 0L ? 400L : now - lastTapAt;
        lastTapAt = now;
        Macros.Step st = new Macros.Step();
        st.x = Macros.clamp01(x / Math.max(1, mirror.getWidth()));
        st.y = Macros.clamp01(y / Math.max(1, mirror.getHeight()));
        st.delay = Macros.clampDelay(delay);
        macroSteps.add(st);
        Prefs.setS(this, "macro", Macros.join(macroSteps));
    }

    private void playMacro() {
        List<Macros.Step> steps = Macros.parse(Prefs.s(this, "macro", ""));
        if (steps.isEmpty()) {
            toast("مفيش ماكرو متسجل");
            return;
        }
        if (recording) {
            recording = false;
            updateMacroBtn();
        }
        if (!TouchInjector.ready()) {
            toast("فعّل خدمة إمكانية الوصول الأول");
            return;
        }
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        Regions.R r = region();
        if (TouchInjector.sequence(steps, r.l, r.t, r.r, r.b, dm.widthPixels, dm.heightPixels)) {
            toast("بيتشغّل: " + steps.size() + " لمسة");
        } else {
            toast("التشغيل فشل، جرب تاني");
        }
    }

    /** Ghost Touch Shield: an almost invisible layer over the broken area that swallows touches. */
    private void toggleShield() {
        boolean on = !Prefs.b(this, "shield", false);
        Prefs.setB(this, "shield", on);
        if (on) {
            showShield();
            toast("الدرع شغال: أي لمسة على المنطقة المكسورة هتتبلع");
        } else {
            hideShield();
            toast("الدرع اتقفل");
        }
    }

    private void showShield() {
        hideShield();
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        Regions.R r = region();
        int sw = Math.max(1, Math.round((r.r - r.l) * dm.widthPixels));
        int sh = Math.max(1, Math.round((r.b - r.t) * dm.heightPixels));
        View v = new View(this);
        v.setBackgroundColor(0x06000000);
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent e) {
                return true;
            }
        });
        shieldLp = new WindowManager.LayoutParams(sw, sh,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        shieldLp.gravity = Gravity.TOP | Gravity.START;
        shieldLp.x = Math.round(r.l * dm.widthPixels);
        shieldLp.y = Math.round(r.t * dm.heightPixels);
        try {
            wmAdd(v, shieldLp);
            shieldView = v;
            raisePanelAndTab();
        } catch (Exception e) {
            shieldView = null;
            toast("مش قادر أضيف الدرع، اتأكد من إذن الظهور فوق التطبيقات");
        }
    }

    private void hideShield() {
        if (shieldView != null) {
            try {
                wmRemove(shieldView);
            } catch (Exception ignored) {
            }
            shieldView = null;
        }
    }

    /** Keeps the panel and its floating button above every other overlay window. */
    private void raisePanelAndTab() {
        if (panel != null && panel.getParent() != null) {
            try {
                wmRemove(panel);
                wmAdd(panel, panelLp);
            } catch (Exception ignored) {
            }
        }
        if (pill != null) {
            try {
                wmRemove(pill);
                wmAdd(pill, pillLp);
            } catch (Exception ignored) {
            }
        }
    }

    private void toggleRescue() {
        if (rescueView != null) {
            hideRescue();
            toast("شريط الإنقاذ اتقفل");
            return;
        }
        showRescue();
    }

    private void showRescue() {
        hideRescue();
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF00B1220);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), 0x99FFC46B);
        box.setBackground(bg);
        box.setPadding(dp(6), dp(6), dp(6), dp(6));

        LinearLayout r1 = new LinearLayout(this);
        r1.setOrientation(LinearLayout.HORIZONTAL);
        r1.addView(rescueBtn("رجوع", new Runnable() {
            public void run() {
                act(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);
            }
        }));
        r1.addView(rescueBtn("رئيسية", new Runnable() {
            public void run() {
                act(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);
            }
        }));
        r1.addView(rescueBtn("أخيرة", new Runnable() {
            public void run() {
                act(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS);
            }
        }));
        box.addView(r1, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44)));

        LinearLayout r2 = new LinearLayout(this);
        r2.setOrientation(LinearLayout.HORIZONTAL);
        r2.addView(rescueBtn("إشعارات", new Runnable() {
            public void run() {
                act(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS);
            }
        }));
        r2.addView(rescueBtn("قفل", new Runnable() {
            public void run() {
                if (Build.VERSION.SDK_INT >= 28) {
                    act(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN);
                } else {
                    toast("القفل محتاج أندرويد ٩ أو أحدث");
                }
            }
        }));
        r2.addView(rescueBtn("إغلاق", new Runnable() {
            public void run() {
                hideRescue();
            }
        }));
        box.addView(r2, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44)));

        rescueLp = new WindowManager.LayoutParams(
                Math.min(dm.widthPixels - dp(16), dp(320)),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        rescueLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        rescueLp.y = dp(60);
        try {
            wmAdd(box, rescueLp);
            rescueView = box;
        } catch (Exception e) {
            rescueView = null;
            toast("مش قادر أعرض شريط الإنقاذ");
        }
    }

    private void hideRescue() {
        if (rescueView != null) {
            try {
                wmRemove(rescueView);
            } catch (Exception ignored) {
            }
            rescueView = null;
        }
    }

    private TextView rescueBtn(String text, final Runnable r) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(12);
        t.setTextColor(0xFFFFE2B8);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x33FFFFFF);
        g.setCornerRadius(dp(8));
        t.setBackground(g);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                r.run();
            }
        });
        t.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        return t;
    }

    // ---------------------------------------------------------------- capture

    private void startProjection(int code, Intent data) {
        try {
            MediaProjectionManager mpm =
                    (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            projection = mpm.getMediaProjection(code, data);
            if (projection == null) {
                state = "التصوير مرفوض";
                return;
            }
            projection.registerCallback(new MediaProjection.Callback() {
                @Override
                public void onStop() {
                    releaseDisplay();
                    state = "التصوير وقف";
                    updateDbg(true);
                }
            }, h);
            buildDisplay();
            CrashLog.mark(this, "svc.projection ok");
        } catch (Exception e) {
            CrashLog.record(this, e);
            releaseDisplay();
            state = "خطأ تصوير";
        }
    }

    private void buildDisplay() {
        if (projection == null) {
            return;
        }
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        vw = Math.max(1, Math.round(dm.widthPixels * SCALE));
        vh = Math.max(1, Math.round(dm.heightPixels * SCALE));
        scaleX = vw / (float) Math.max(1, dm.widthPixels);
        try {
            reader = ImageReader.newInstance(vw, vh, PixelFormat.RGBA_8888, 3);
            reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                @Override
                public void onImageAvailable(ImageReader r) {
                    grab();
                }
            }, h);
            display = projection.createVirtualDisplay("touchbridge", vw, vh, dm.densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, h);
            state = "شغال";
        } catch (Exception e) {
            releaseDisplay();
            state = "خطأ شاشة";
        }
        updateDbg(true);
    }

    private void releaseDisplay() {
        frame = null;
        spare = null;
        rows = 0;
        try {
            if (display != null) {
                display.release();
            }
        } catch (Exception ignored) {
        }
        display = null;
        try {
            if (reader != null) {
                reader.close();
            }
        } catch (Exception ignored) {
        }
        reader = null;
        if (mirror != null) {
            mirror.invalidate();
        }
    }

    private void grab() {
        ImageReader r = reader;
        if (r == null) {
            return;
        }
        Image img = null;
        try {
            img = r.acquireLatestImage();
            if (img == null) {
                return;
            }
            long now = SystemClock.uptimeMillis();
            // Keep capturing while the panel is hidden too, so it is live the instant it opens.
            if (now - lastFrame < FRAME_MS) {
                return;
            }
            lastFrame = now;

            Image.Plane pl = img.getPlanes()[0];
            ByteBuffer buf = pl.getBuffer();
            int rowStride = pl.getRowStride();
            int pixStride = pl.getPixelStride();
            int padded = rowStride / Math.max(1, pixStride);
            if (padded <= 0) {
                return;
            }
            Regions.R reg = region();
            int top = Math.max(0, Math.min(Math.round(reg.t * vh), vh - 1));
            int bottom = Math.max(top + 1, Math.min(Math.round(reg.b * vh), vh));
            int nrows = bottom - top;
            int start = top * rowStride;
            int need = padded * nrows * 4;
            if (start + need > buf.capacity()) {
                nrows = Math.max(1, (buf.capacity() - start) / Math.max(1, rowStride));
                need = padded * nrows * 4;
            }
            if (need <= 0 || start < 0) {
                return;
            }
            buf.position(start);
            if (spare == null || spare.isRecycled()
                    || spare.getWidth() != padded || spare.getHeight() != nrows) {
                spare = Bitmap.createBitmap(padded, nrows, Bitmap.Config.ARGB_8888);
            }
            spare.copyPixelsFromBuffer(buf);

            Bitmap old = frame;
            frame = spare;
            spare = old;
            rows = nrows;
            srcX0 = Math.max(0, Math.min(Math.round(reg.l * vw), padded - 1));
            srcX1 = Math.max(srcX0 + 1, Math.min(Math.round(reg.r * vw), padded));
            blank = isBlank(frame, nrows);
            lastGood = now;
            frames++;
            fpsFrames++;
            if (now - fpsWindowAt >= 1000) {
                fps = (int) Math.round(fpsFrames * 1000.0 / Math.max(1, now - fpsWindowAt));
                fpsWindowAt = now;
                fpsFrames = 0;
            }
            state = blank ? "سودا" : "شغال";
            if (mirror != null && panelShown) {
                mirror.invalidate();
            }
            updateDbg(false);
        } catch (Exception e) {
            state = "خطأ: " + e.getClass().getSimpleName();
            updateDbg(true);
        } finally {
            if (img != null) {
                try {
                    img.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private boolean isBlank(Bitmap b, int nrows) {
        if (b == null || b.isRecycled() || nrows <= 0) {
            return true;
        }
        int w = Math.min(b.getWidth(), Math.max(1, srcX1));
        int h = Math.min(b.getHeight(), nrows);
        int lit = 0;
        int all = 0;
        for (int gy = 0; gy < 5; gy++) {
            for (int gx = 0; gx < 7; gx++) {
                int x = Math.min(w - 1, Math.max(0, srcX0 + gx * Math.max(1, (srcX1 - srcX0)) / 7));
                int y = Math.min(h - 1, gy * h / 5);
                int c = b.getPixel(x, y);
                int lum = ((c >> 16) & 0xFF) + ((c >> 8) & 0xFF) + (c & 0xFF);
                all++;
                if (lum > 12) {
                    lit++;
                }
            }
        }
        return all == 0 || lit * 100 / all < 4;
    }

    private void updateDbg(boolean force) {
        if (dbg == null) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (!force && now - dbgAt < 400) {
            return;
        }
        dbgAt = now;
        long age = lastGood == 0 ? -1 : now - lastGood;
        dbg.setText(state + " " + fps + "f/s " + (age < 0 ? "-" : age + "ms"));
    }

    private class MirrorView extends View {

        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Rect src = new Rect();
        private final Rect dst = new Rect();
        private final ArrayList<float[]> pts = new ArrayList<float[]>();
        private final float[] out = new float[2];
        private final Path gesture = new Path();
        private long downAt;
        private float dotX = -1f, dotY = -1f;
        boolean cursorMode;
        float cursorX = -1f, cursorY = -1f;

        private boolean pinching;
        private float p1x, p1y, p2x, p2y, q1x, q1y, q2x, q2y, d0;
        private long pinchAt;

        MirrorView(Context c) {
            super(c);
            cursorMode = Prefs.b(c, "cursorMode", false);
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            dst.set(0, 0, w, h);
            Bitmap f = frame;
            boolean drawn = false;
            if (f != null && !f.isRecycled() && rows > 0) {
                src.set(srcX0, 0, srcX1, Math.min(rows, f.getHeight()));
                if (src.width() > 0 && src.height() > 0) {
                    c.drawBitmap(f, src, dst, p);
                    drawn = true;
                }
            }
            if (!drawn) {
                c.drawColor(0xFF101826);
                t.setStyle(Paint.Style.STROKE);
                t.setStrokeWidth(1f);
                t.setColor(0x2EFFFFFF);
                int step = dp(26);
                for (int x = step; x < w; x += step) {
                    c.drawLine(x, 0, x, h, t);
                }
                for (int y = step; y < h; y += step) {
                    c.drawLine(0, y, w, y, t);
                }
                t.setStyle(Paint.Style.FILL);
                t.setColor(0xFF8FA0BC);
                t.setTextSize(dp(12));
                t.setTextAlign(Paint.Align.CENTER);
                c.drawText(TouchInjector.ready() ? "مفيش صورة، اللمس مقفول"
                        : "فعّل خدمة إمكانية الوصول", w / 2f, h / 2f, t);
            }
            if (cursorMode && cursorX >= 0) {
                t.setStyle(Paint.Style.STROKE);
                t.setStrokeWidth(dp(2));
                t.setColor(0xFFFFC46B);
                c.drawCircle(cursorX, cursorY, dp(12), t);
                c.drawLine(cursorX - dp(18), cursorY, cursorX - dp(6), cursorY, t);
                c.drawLine(cursorX + dp(6), cursorY, cursorX + dp(18), cursorY, t);
                c.drawLine(cursorX, cursorY - dp(18), cursorX, cursorY - dp(6), t);
                c.drawLine(cursorX, cursorY + dp(6), cursorX, cursorY + dp(18), t);
                t.setStyle(Paint.Style.FILL);
            }
            if (dotX >= 0) {
                t.setColor(0x883B82F6);
                c.drawCircle(dotX, dotY, dp(13), t);
                t.setColor(0xFFFFFFFF);
                c.drawCircle(dotX, dotY, dp(5), t);
            }
        }

        /** Panel point -> real screen point inside the marked region. */
        private void toReal(float px, float py) {
            DisplayMetrics dm = new DisplayMetrics();
            wm.getDefaultDisplay().getRealMetrics(dm);
            int W = dm.widthPixels;
            int H = dm.heightPixels;
            Regions.R r = region();
            float fx = px / (float) Math.max(1, getWidth());
            float fy = py / (float) Math.max(1, getHeight());
            out[0] = Math.max(0, Math.min(W - 1, (r.l + fx * (r.r - r.l)) * W));
            out[1] = Math.max(0, Math.min(H - 1, (r.t + fy * (r.b - r.t)) * H));
        }

        private void addPoint(float x, float y) {
            if (!pts.isEmpty()) {
                float[] last = pts.get(pts.size() - 1);
                float dx = x - last[0];
                float dy = y - last[1];
                if (dx * dx + dy * dy < dp(3) * dp(3)) {
                    return;
                }
            }
            pts.add(new float[]{x, y});
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_POINTER_DOWN && e.getPointerCount() >= 2) {
                pinching = true;
                pinchAt = SystemClock.elapsedRealtime();
                p1x = e.getX(0);
                p1y = e.getY(0);
                p2x = e.getX(1);
                p2y = e.getY(1);
                d0 = (float) Math.hypot(p2x - p1x, p2y - p1y);
                q1x = p1x;
                q1y = p1y;
                q2x = p2x;
                q2y = p2y;
                return true;
            }
            if (pinching) {
                if (action == MotionEvent.ACTION_MOVE && e.getPointerCount() >= 2) {
                    q1x = e.getX(0);
                    q1y = e.getY(0);
                    q2x = e.getX(1);
                    q2y = e.getY(1);
                } else if (action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_UP
                        || action == MotionEvent.ACTION_CANCEL) {
                    pinching = false;
                    if (action != MotionEvent.ACTION_CANCEL) {
                        firePinch(SystemClock.elapsedRealtime() - pinchAt);
                    }
                }
                return true;
            }
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    pts.clear();
                    downAt = SystemClock.elapsedRealtime();
                    addPoint(e.getX(), e.getY());
                    dotX = e.getX();
                    dotY = e.getY();
                    if (cursorMode) {
                        cursorX = e.getX();
                        cursorY = e.getY();
                    }
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    dotX = e.getX();
                    dotY = e.getY();
                    if (cursorMode) {
                        cursorX = e.getX();
                        cursorY = e.getY();
                    } else {
                        addPoint(e.getX(), e.getY());
                    }
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    boolean cancel = action == MotionEvent.ACTION_CANCEL;
                    long dur = SystemClock.elapsedRealtime() - downAt;
                    dotX = -1f;
                    if (!cancel) {
                        if (PanelService.this.recording) {
                            recordTap(e.getX(), e.getY());
                        } else if (cursorMode) {
                            fireAtCursor(dur);
                        } else {
                            fire(dur);
                        }
                    }
                    pts.clear();
                    invalidate();
                    return true;
                }
            }
            return true;
        }

        private boolean gate(boolean force) {
            if (!TouchInjector.ready()) {
                say("شغّل خدمة إمكانية الوصول من الإعدادات عشان اللوحة تنفذ اللمس");
                try {
                    startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Exception ignored) {
                }
                return false;
            }
            try {
                KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
                if (km != null && km.isKeyguardLocked()) {
                    say("الشاشة مقفولة. أندرويد مش بيسمح بأي لمسة أو صورة وقت القفل، افتح القفل الأول.");
                    return false;
                }
            } catch (Exception ignored) {
            }
            long now = SystemClock.uptimeMillis();
            boolean fresh = lastGood > 0 && now - lastGood <= STALE_MS && frame != null;
            if (!fresh) {
                say("الصورة واقفة، مش هبعت اللمسة. اقفل اللوحة وافتحها تاني.");
                return false;
            }
            if (blank && !force) {
                say("الصورة سودا (تطبيق محمي غالباً). اللمس مش هيتبعت. اضغط مطول لو متأكد.");
                return false;
            }
            return true;
        }

        private void fire(long dur) {
            if (pts.isEmpty() || !gate(dur >= 800)) {
                return;
            }
            gesture.reset();
            toReal(pts.get(0)[0], pts.get(0)[1]);
            gesture.moveTo(out[0], out[1]);
            for (int i = 1; i < pts.size(); i++) {
                toReal(pts.get(i)[0], pts.get(i)[1]);
                gesture.lineTo(out[0], out[1]);
            }
            long d = pts.size() > 1 ? Math.max(120L, Math.min(dur, 4000L))
                    : Math.max(60L, Math.min(dur, 1500L));
            TouchInjector.stroke(gesture, d);
        }

        private void fireAtCursor(long dur) {
            if (cursorX < 0 || !gate(dur >= 800)) {
                return;
            }
            toReal(cursorX, cursorY);
            gesture.reset();
            gesture.moveTo(out[0], out[1]);
            long d = dur >= 500 ? Math.min(dur, 1500L) : 60L;
            TouchInjector.stroke(gesture, d);
        }

        private void firePinch(long dur) {
            if (!gate(true)) {
                return;
            }
            toReal(p1x, p1y);
            float a0x = out[0], a0y = out[1];
            toReal(q1x, q1y);
            float a1x = out[0], a1y = out[1];
            toReal(p2x, p2y);
            float b0x = out[0], b0y = out[1];
            toReal(q2x, q2y);
            float b1x = out[0], b1y = out[1];
            Path pa = new Path();
            pa.moveTo(a0x, a0y);
            pa.lineTo(a1x, a1y);
            Path pb = new Path();
            pb.moveTo(b0x, b0y);
            pb.lineTo(b1x, b1y);
            long d = Math.max(120L, Math.min(dur, 3000L));
            if (!TouchInjector.strokes(new Path[]{pa, pb}, d)) {
                say("التكبير بأصبعين مش مدعوم على الجهاز ده");
            }
        }
    }

    private void say(String s) {
        try {
            Toast.makeText(this, s, Toast.LENGTH_LONG).show();
        } catch (Exception ignored) {
        }
    }

    private void toast(String s) {
        try {
            Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) {
        }
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        releaseDisplay();
        buildDisplay();
        refreshRegion();
        hidePill();
        if (!panelShown) {
            showPill();
        }
    }

    @Override
    public void onDestroy() {
        hideShield();
        hideRescue();
        instance = null;
        Prefs.setB(this, "panelOn", false);
        releaseDisplay();
        try {
            if (projection != null) {
                projection.stop();
            }
        } catch (Exception ignored) {
        }
        projection = null;
        if (panel != null && panel.getParent() != null) {
            try {
                wmRemove(panel);
            } catch (Exception ignored) {
            }
        }
        panel = null;
        hidePill();
        super.onDestroy();
    }

    // ---------------------------------------------------------------- notification

    // WindowManager calls fail in the wild (token gone, permission pulled, display switched).
    // None of that may crash the app: record it and carry on without that window.
    private boolean wmAdd(View v, WindowManager.LayoutParams lp) {
        if (wm == null || v == null) {
            return false;
        }
        try {
            wm.addView(v, lp);
            return true;
        } catch (Throwable e) {
            CrashLog.record(this, e);
            return false;
        }
    }

    private boolean wmUpdate(View v, WindowManager.LayoutParams lp) {
        if (wm == null || v == null) {
            return false;
        }
        try {
            wm.updateViewLayout(v, lp);
            return true;
        } catch (Throwable e) {
            CrashLog.record(this, e);
            return false;
        }
    }

    private boolean wmRemove(View v) {
        if (wm == null || v == null) {
            return false;
        }
        try {
            wm.removeView(v);
            return true;
        } catch (Throwable e) {
            CrashLog.record(this, e);
            return false;
        }
    }

    private Notification buildNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "لوحة الشاشة",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        PendingIntent togglePi = PendingIntent.getService(this, 11,
                new Intent(this, PanelService.class).setAction(ACTION_TOGGLE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stopPi = PendingIntent.getService(this, 12,
                new Intent(this, PanelService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = new Notification.Builder(this, CHANNEL);
        b.setSmallIcon(R.drawable.ic_lock)
                .setContentTitle("لوحة الشاشة شغالة")
                .setContentText(panelShown ? "اللوحة ظاهرة. تقدر تخفيها من هنا"
                        : "اللوحة مخفية. تقدر تظهرها من هنا")
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, R.drawable.ic_lock),
                        panelShown ? "إخفاء" : "إظهار", togglePi).build())
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, R.drawable.ic_lock),
                        "إيقاف", stopPi).build());
        return b.build();
    }

    private void updateNotification() {
        try {
            NotificationManager nm =
                    (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            nm.notify(NOTIF_ID, buildNotification());
        } catch (Exception ignored) {
        }
    }
}
