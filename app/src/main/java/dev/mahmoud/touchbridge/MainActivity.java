package dev.mahmoud.touchbridge;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

public class MainActivity extends Activity {

    private static final int BG = 0xFF0B1220;
    private static final int CARD = 0xFF141C2B;
    private static final int BLUE = 0xFF2563FF;

    private static final int REQ_REGION = 21;
    private static final int REQ_PROJ = 22;

    private LinearLayout root;
    private LinearLayout regionBox;
    private TextView overlayBanner;
    private TextView a11yBanner;
    private TextView bigText;
    private TextView status;
    private TextView alphaBtn;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        CrashLog.install(this);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        buildUi();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable box(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        if (bold) {
            tv.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        }
        return tv;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(24), dp(18), dp(28));
        scroll.addView(root);

        // header
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        TextView name = text("TouchBridge", 26, Color.WHITE, true);
        name.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        head.addView(name);
        head.addView(text("بريدج اللمس — نسخة تجريبية", 13, 0xFF8FA0BC, false));
        root.addView(head);

        // banners
        overlayBanner = banner("محتاج إذن الظهور فوق التطبيقات. دوس هنا", 0xFFFFD27A);
        overlayBanner.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            }
        });
        a11yBanner = banner("محتاج تشغّل خدمة إمكانية الوصول. دوس هنا", 0xFFFFD27A);
        a11yBanner.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        });

        // big toggle
        LinearLayout big = new LinearLayout(this);
        big.setOrientation(LinearLayout.HORIZONTAL);
        big.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF4F9BFF, 0xFF2563FF});
        bg.setCornerRadius(dp(28));
        big.setBackground(bg);
        big.setPadding(dp(18), dp(16), dp(18), dp(16));
        bigText = text("تشغيل اللوحة", 20, Color.WHITE, true);
        big.addView(bigText);
        big.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Prefs.b(MainActivity.this, "panelOn", false)) {
                    startService(new Intent(MainActivity.this, PanelService.class)
                            .setAction(PanelService.ACTION_STOP));
                } else {
                    startPanel();
                }
            }
        });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bp.topMargin = dp(14);
        root.addView(big, bp);

        status = text("", 13, 0xFF9FB0CC, false);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(8), 0, dp(4));
        root.addView(status);

        // regions
        section("مناطق الكسر");
        regionBox = new LinearLayout(this);
        regionBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(regionBox);

        LinearLayout add = row("أضف منطقة", "حدد مستطيل على الشاشة", 0xFF3A2B0F, "＋");
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivityForResult(new Intent(MainActivity.this, RegionActivity.class),
                        REQ_REGION);
            }
        });
        root.addView(add, marginTop(10));

        // panel settings
        section("إعدادات اللوحة");
        LinearLayout alphaRow = row("شفافية اللوحة", "دوس لتغيير الشفافية", 0xFF1E2A44, "◐");
        alphaBtn = (TextView) alphaRow.getChildAt(2);
        alphaRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int[] steps = {255, 230, 205, 180, 155};
                int cur = Prefs.i(MainActivity.this, "pAlpha", 255);
                int next = steps[0];
                for (int i = 0; i < steps.length; i++) {
                    if (steps[i] == cur) {
                        next = steps[(i + 1) % steps.length];
                        break;
                    }
                }
                Prefs.setI(MainActivity.this, "pAlpha", next);
                refresh();
            }
        });
        root.addView(alphaRow, marginTop(10));

        root.addView(toggleRow("أرقام التشخيص", "تظهر فوق اللوحة: سرعة التحديث وعمر الصورة",
                "debug", true), marginTop(8));
        root.addView(toggleRow("اللوحة ظاهرة افتراضياً", "لو مفيش قاعدة للتطبيق اللي قدامك",
                "panelDefault", true), marginTop(8));
        root.addView(toggleRow("وضع المؤشر", "تحرك مؤشر وتدوس تنفذ في مكانه", "cursorMode", false),
                marginTop(8));

        // repair tools
        section("أدوات الإصلاح");
        LinearLayout mapper = row("فاحص المنطقة الميتة", "شبكة تكشف أي جزء من الشاشة مش بيستجيب",
                0xFF12303A, "▦");
        mapper.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, MapperActivity.class));
            }
        });
        root.addView(mapper, marginTop(10));

        LinearLayout rep = row("تقرير فحص الجهاز", "ملخص جاهز تبعته لفني الصيانة", 0xFF2A2A3A, "▤");
        rep.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, ReportActivity.class));
            }
        });
        root.addView(rep, marginTop(8));

        LinearLayout macros = row("الماكرو", "تسجيل لمسات متكررة وتشغيلها من اللوحة",
                0xFF2E2547, "▶");
        macros.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int n = Macros.parse(Prefs.s(MainActivity.this, "macro", "")).size();
                Prefs.setS(MainActivity.this, "macro", "");
                Toast.makeText(MainActivity.this,
                        n == 0 ? "مفيش ماكرو متسجل. سجله من زر «● تسجيل» في اللوحة"
                                : "اتمسح الماكرو (" + n + " لمسة)",
                        Toast.LENGTH_LONG).show();
                refresh();
            }
        });
        root.addView(macros, marginTop(8));

        // per app
        section("لكل تطبيق");
        LinearLayout apps = row("إعدادات لكل تطبيق", "إظهار أو إخفاء اللوحة حسب التطبيق", 0xFF2E2547, "▤");
        apps.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, AppsActivity.class));
            }
        });
        root.addView(apps, marginTop(10));

        TextView lockNote = text("وقت قفل الشاشة أندرويد بيمنع التصوير واللمس لأي تطبيق، "
                + "فاللوحة مش هتشتغل غير بعد فتح القفل.", 12, 0xFF8FA0BC, false);
        lockNote.setPadding(0, dp(18), 0, dp(4));
        root.addView(lockNote);

        setContentView(scroll);
    }

    private LinearLayout.LayoutParams marginTop(int v) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(v);
        return p;
    }

    private TextView banner(String s, int color) {
        TextView t = text(s, 13, color, true);
        t.setBackground(box(0xFF3A2B0F, 14));
        t.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams p = marginTop(10);
        root.addView(t, p);
        return t;
    }

    private void section(String title) {
        TextView t = text(title, 17, Color.WHITE, true);
        t.setPadding(0, dp(20), 0, dp(6));
        root.addView(t);
    }

    private LinearLayout row(String title, String sub, int tint, String glyph) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(box(CARD, 16));
        row.setPadding(dp(12), dp(10), dp(12), dp(10));

        FrameLayout badge = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(tint);
        badge.setBackground(g);
        TextView gl = text(glyph, 16, Color.WHITE, true);
        gl.setGravity(Gravity.CENTER);
        badge.addView(gl, new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER));
        row.addView(badge, new LinearLayout.LayoutParams(dp(46), dp(46)));

        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.setPadding(dp(10), 0, dp(6), 0);
        tx.addView(text(title, 15, Color.WHITE, true));
        tx.addView(text(sub, 11, 0xFF8FA0BC, false));
        row.addView(tx, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView right = text("", 13, 0xFF8FA0BC, false);
        row.addView(right);
        return row;
    }

    private LinearLayout toggleRow(String title, String sub, final String key, boolean def) {
        LinearLayout row = row(title, sub, 0xFF1F3A2E, "•");
        Switch sw = new Switch(this);
        sw.setChecked(Prefs.b(this, key, def));
        row.removeViewAt(row.getChildCount() - 1);
        row.addView(sw);
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton v, boolean on) {
                Prefs.setB(MainActivity.this, key, on);
            }
        });
        return row;
    }

    private void refresh() {
        boolean overlay = Settings.canDrawOverlays(this);
        overlayBanner.setVisibility(overlay ? View.GONE : View.VISIBLE);

        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        boolean a11y = enabled != null && enabled.contains(getPackageName() + "/");
        a11yBanner.setVisibility(a11y ? View.GONE : View.VISIBLE);

        boolean on = Prefs.b(this, "panelOn", false);
        bigText.setText(on ? "إيقاف اللوحة" : "تشغيل اللوحة");

        int alpha = Prefs.i(this, "pAlpha", 255);
        if (alphaBtn != null) {
            alphaBtn.setText(Math.round(alpha * 100f / 255f) + "%");
        }

        StringBuilder sb = new StringBuilder();
        if (!a11y) {
            sb.append("خدمة إمكانية الوصول مقفولة، اللمس مش هيتنفذ");
        } else if (!overlay) {
            sb.append("إذن الظهور فوق التطبيقات ناقص");
        } else if (on) {
            sb.append("اللوحة شغالة");
        } else {
            sb.append("جاهز. شغّل اللوحة عشان تبدأ");
        }
        if (!CrashLog.read(this).isEmpty()) {
            sb.append(" · فيه سجل عطل في تقرير الفحص");
        }
        if (!CrashLog.read(this).isEmpty()) {
            sb.append(" · فيه سجل عطل في تقرير الفحص");
        }
        status.setText(sb.toString());

        rebuildRegions();
    }

    private void rebuildRegions() {
        regionBox.removeAllViews();
        List<Regions.R> list = Regions.load(this);
        if (list.isEmpty()) {
            TextView empty = text("مفيش مناطق. أضف منطقة الأول.", 12, 0xFF8FA0BC, false);
            empty.setPadding(dp(4), dp(4), dp(4), dp(4));
            regionBox.addView(empty);
            return;
        }
        int sel = Regions.selectedIndex(this);
        for (int i = 0; i < list.size(); i++) {
            final Regions.R r = list.get(i);
            String sub = Math.round(r.l * 100) + "% - " + Math.round(r.r * 100) + "% عرض · "
                    + Math.round(r.t * 100) + "% - " + Math.round(r.b * 100) + "% طول";
            LinearLayout row = row(r.name + (i == sel ? "  ✓" : ""), sub,
                    i == sel ? 0xFF1B3B6F : 0xFF1E2A44, "▭");
            final int index = i;
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Prefs.setI(MainActivity.this, "selRegion", index);
                    startService(new Intent(MainActivity.this, PanelService.class)
                            .setAction(PanelService.ACTION_START));
                    refresh();
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    startActivityForResult(new Intent(MainActivity.this, RegionActivity.class)
                            .putExtra("name", r.name), REQ_REGION);
                    return true;
                }
            });
            regionBox.addView(row, marginTop(8));
        }
        TextView hint = text("دوس على منطقة تختارها. ضغط مطول تعدلها.", 11, 0xFF6F7F99, false);
        hint.setPadding(dp(4), dp(6), dp(4), 0);
        regionBox.addView(hint);
    }

    private void startPanel() {
        CrashLog.mark(this, "startPanel");
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "محتاج إذن الظهور فوق التطبيقات الأول", Toast.LENGTH_LONG).show();
            return;
        }
        if (Regions.load(this).isEmpty()) {
            CrashLog.mark(this, "startPanel: no regions");
            Toast.makeText(this, "أضف منطقة الأول", Toast.LENGTH_LONG).show();
            return;
        }
        CrashLog.mark(this, "startPanel: regions ok, consent=" + Prefs.b(this, "consent", false));
        if (!Prefs.b(this, "consent", false)) {
            showDisclosure();
            return;
        }
        askProjection();
    }

    private void showDisclosure() {
        new android.app.AlertDialog.Builder(this)
                .setTitle("قبل ما نشغّل اللوحة")
                .setMessage("التطبيق بيستخدم خدمة إمكانية الوصول عشان ينفّذ اللمس في الجزء المكسور بدل منك.\n\n"
                        + "• اللمس بيتم بس في اللحظة اللي بتلمس فيها اللوحة، ومفيش أي حاجة بتتعمل لوحدها.\n"
                        + "• مفيش أي بيانات بتتقرأ ولا بتتبعت، والصورة بتفضل على الجهاز.\n"
                        + "• لو الصورة واقفة أو سودا، التطبيق مش بيبعت أي لمسة.\n"
                        + "• تقدر توقفها في أي وقت من الإشعار أو من إعدادات إمكانية الوصول.")
                .setPositiveButton("موافق، كمّل", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        Prefs.setB(MainActivity.this, "consent", true);
                        askProjection();
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void askProjection() {
        try {
            android.media.projection.MediaProjectionManager mpm =
                    (android.media.projection.MediaProjectionManager)
                            getSystemService(MEDIA_PROJECTION_SERVICE);
            CrashLog.mark(this, "askProjection: intent ready");
            startActivityForResult(mpm.createScreenCaptureIntent(), REQ_PROJ);
        } catch (Exception e) {
            CrashLog.record(this, e);
            startPanelService(null, 0);
        }
    }

    private void startPanelService(Intent data, int code) {
        Intent i = new Intent(this, PanelService.class).setAction(PanelService.ACTION_START);
        if (data != null) {
            i.putExtra(PanelService.EXTRA_CODE, code);
            i.putExtra(PanelService.EXTRA_DATA, data);
        }
        try {
            CrashLog.mark(this, "startPanelService: hasData=" + (data != null));
            startForegroundService(i);
            CrashLog.mark(this, "startPanelService: started");
            Toast.makeText(this, "اللوحة ظهرت. حرّكها من الشريط اللي فوقها.", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            CrashLog.record(this, e);
            Toast.makeText(this, "مقدرتش أشغّل اللوحة", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_PROJ) {
            CrashLog.mark(this, "projection result res=" + res);
            startPanelService(res == RESULT_OK ? data : null, res);
            return;
        }
        if (req == REQ_REGION && res == RESULT_OK) {
            refresh();
        }
    }
}
