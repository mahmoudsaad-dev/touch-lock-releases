package com.mahmoud.touchlock;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private static final int BG = 0xFF0B1220;
    private static final int CARD = 0xFF141C2B;
    private static final int BLUE = 0xFF3B82F6;

    private LinearLayout root;
    private TextView statusLine;
    private TextView bigText;
    private TextView permBanner;
    private LinearLayout cellVisible;
    private LinearLayout cellBlack;
    private View bigButton;
    private android.widget.Switch bubbleSwitch;

    private static final int REQ_AREA = 77;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        buildUi();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            Strict.unpinIfStray(this);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        Strict.unpinIfStray(this);
        if (Strict.active(this)) {
            // A strict or instant lock is running: go straight back to the lock screen.
            Strict.launchActivity(this);
        }
        if (Strict.scheduled(this)) {
            startService(new Intent(this, StrictService.class).setAction(StrictService.ACTION_CHECK));
        }
        refresh();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable box(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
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
        root.setPadding(dp(20), dp(20), dp(20), dp(28));
        scroll.addView(root);

        // header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(new HomeViews.Logo(this));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(12), 0, 0, 0);
        TextView name = new TextView(this);
        name.setText("TouchLock");
        name.setTextSize(26);
        name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        name.setTextColor(Color.WHITE);
        name.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        titles.addView(name);
        titles.addView(text("حماية طفلك وانت فاتح التليفون بضغطة زرار", 13, 0xFF8FA0BC, false));
        header.addView(titles, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        HomeViews.Gear gear = new HomeViews.Gear(this);
        gear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPage("perm");
            }
        });
        header.addView(gear);
        root.addView(header);

        // permission banner
        permBanner = text("محتاج إذن الظهور فوق التطبيقات. دوس هنا لتفعيله", 14, 0xFFFFD27A, true);
        permBanner.setBackground(box(0xFF3A2B0F, 14));
        permBanner.setPadding(dp(16), dp(12), dp(16), dp(12));
        permBanner.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            }
        });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bp.topMargin = dp(12);
        root.addView(permBanner, bp);

        // hero
        root.addView(new HomeViews.Hero(this), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // modes
        LinearLayout modes = new LinearLayout(this);
        modes.setOrientation(LinearLayout.HORIZONTAL);
        modes.setBackground(box(CARD, 20));
        cellVisible = modeCell("monitor", "الشاشة ظاهرة", "الفيديو يفضل ظاهر", false);
        cellBlack = modeCell("moon", "شاشة سودا", "تقلل استخدام الطفل للموبايل", true);
        modes.addView(cellVisible, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        modes.addView(cellBlack, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(modes, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // floating button toggle
        LinearLayout fb = new LinearLayout(this);
        fb.setOrientation(LinearLayout.HORIZONTAL);
        fb.setGravity(Gravity.CENTER_VERTICAL);
        fb.setBackground(box(CARD, 18));
        fb.setPadding(dp(14), dp(10), dp(14), dp(10));
        fb.addView(new DemoView(this, "bubble", 44), new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout ft = new LinearLayout(this);
        ft.setOrientation(LinearLayout.VERTICAL);
        ft.setPadding(dp(10), 0, dp(8), 0);
        ft.addView(text("الزرار العائم", 16, Color.WHITE, true));
        ft.addView(text("علامة في حافة الشاشة تفتح القفل بسرعة", 12, 0xFF8FA0BC, false));
        fb.addView(ft, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        bubbleSwitch = new android.widget.Switch(this);
        fb.addView(bubbleSwitch);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fp.topMargin = dp(12);
        root.addView(fb, fp);

        // big button
        LinearLayout big = new LinearLayout(this);
        big.setOrientation(LinearLayout.HORIZONTAL);
        big.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF4F9BFF, 0xFF2563FF});
        bg.setCornerRadius(dp(36));
        big.setBackground(bg);
        big.setPadding(dp(20), dp(18), dp(20), dp(18));
        big.addView(new HomeViews.Icon(this, "lock", Color.WHITE, 30));
        bigText = text("تجربة القفل", 22, Color.WHITE, true);
        bigText.setPadding(dp(12), 0, 0, 0);
        big.addView(bigText);
        big.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Prefs.locked(MainActivity.this)) {
                    startService(new Intent(MainActivity.this, LockService.class)
                            .setAction(LockService.ACTION_UNLOCK));
                } else {
                    startLock();
                }
            }
        });
        bigButton = big;
        ObjectAnimator sx = ObjectAnimator.ofFloat(big, View.SCALE_X, 1f, 1.025f);
        ObjectAnimator sy = ObjectAnimator.ofFloat(big, View.SCALE_Y, 1f, 1.025f);
        for (ObjectAnimator a : new ObjectAnimator[]{sx, sy}) {
            a.setDuration(1100);
            a.setRepeatCount(ValueAnimator.INFINITE);
            a.setRepeatMode(ValueAnimator.REVERSE);
            a.start();
        }
        LinearLayout.LayoutParams bgp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bgp.topMargin = dp(14);
        root.addView(big, bgp);

        LinearLayout area = new LinearLayout(this);
        area.setOrientation(LinearLayout.HORIZONTAL);
        area.setGravity(Gravity.CENTER);
        area.setBackground(box(CARD, 18));
        area.setPadding(dp(16), dp(14), dp(16), dp(14));
        TextView areaT = text("تحديد منطقة القفل", 17, Color.WHITE, true);
        area.addView(areaT);
        TextView areaS = text("  اقفل جزء من الشاشة بس", 12, 0xFF8FA0BC, false);
        area.addView(areaS);
        area.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startAreaFlow();
            }
        });
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ap.topMargin = dp(10);
        root.addView(area, ap);


        statusLine = text("الشاشة تفضل شغالة، واللمس يتمنع", 14, 0xFF9FB0CC, false);
        statusLine.setGravity(Gravity.CENTER);
        statusLine.setPadding(0, dp(10), 0, dp(4));
        root.addView(statusLine);

        // categories
        TextView sec = text("الإعدادات", 18, Color.WHITE, true);
        sec.setPadding(0, dp(22), 0, dp(2));
        root.addView(sec);
        addRow("black", 0xFF1E2A44, "الشاشة وقت القفل", "السواد والإضاءة والاهتزاز والتنبيهات", "lock");
        addRow("corner", 0xFF1F3A2E, "طرق الفك", "إزاي تفك القفل: ضغط مطول أو وقت", "unlock");
        addRow("bubble", 0xFF2E2547, "الزرار العائم", "علامة في حافة الشاشة تفتح ٣ زراير", "bubble");
        addRow("blockKeys", 0xFF3A2424, "القفل بالشروط", "يقفل الموبايل مدة محددة، والتجهيز مرة واحدة", "strict");
        setContentView(scroll);
    }

    private LinearLayout modeCell(String icon, String title, String sub, final boolean black) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(dp(8), dp(14), dp(8), dp(14));
        cell.addView(new HomeViews.Icon(this, icon, Color.WHITE, 26));
        TextView t = text(title, 16, Color.WHITE, true);
        t.setPadding(0, dp(4), 0, 0);
        cell.addView(t);
        TextView s = text(sub, 11, 0xFFC3D0E6, false);
        s.setGravity(Gravity.CENTER);
        cell.addView(s);
        cell.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Prefs.setB(MainActivity.this, "black", black);
                refresh();
            }
        });
        return cell;
    }

    private void addRow(String demo, int tint, String title, String sub, final String cat) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(box(CARD, 18));
        row.setPadding(dp(12), dp(10), dp(14), dp(10));

        FrameLayout badge = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(tint);
        badge.setBackground(g);
        DemoView dv = new DemoView(this, demo, 58);
        badge.addView(dv, new FrameLayout.LayoutParams(dp(58), dp(58), Gravity.CENTER));
        row.addView(badge, new LinearLayout.LayoutParams(dp(58), dp(58)));

        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.setPadding(dp(12), 0, dp(8), 0);
        tx.addView(text(title, 17, Color.WHITE, true));
        TextView s = text(sub, 12, 0xFF8FA0BC, false);
        tx.addView(s);
        row.addView(tx, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(new HomeViews.Icon(this, "chevron", 0xFF8FA0BC, 24));
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPage(cat);
            }
        });
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rp.topMargin = dp(10);
        root.addView(row, rp);
    }

    private void openPage(String cat) {
        startActivity(new Intent(this, SettingsActivity.class)
                .putExtra(SettingsActivity.EXTRA_CAT, cat));
    }

    private void startLock() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "محتاج إذن الظهور فوق التطبيقات الأول", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        Toast.makeText(this, "القفل هيتفك لوحده بعد ١٠ ثواني", Toast.LENGTH_SHORT).show();
        startService(new Intent(this, LockService.class).setAction(LockService.ACTION_LOCK)
                .putExtra(LockService.EXTRA_TRIAL_SECONDS, 10));
    }

    private void startAreaFlow() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "محتاج إذن الظهور فوق التطبيقات الأول", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        try {
            android.media.projection.MediaProjectionManager mpm =
                    (android.media.projection.MediaProjectionManager)
                            getSystemService(MEDIA_PROJECTION_SERVICE);
            startActivityForResult(mpm.createScreenCaptureIntent(), 77);
        } catch (Exception e) {
            startActivity(new Intent(this, AreaActivity.class));
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_AREA) {
            return;
        }
        if (res == RESULT_OK && data != null) {
            Toast.makeText(this, "هصور الشاشة بعد ٤ ثواني. افتح الشاشة اللي عايز تحدد عليها",
                    Toast.LENGTH_LONG).show();
            Intent i = new Intent(this, CaptureService.class)
                    .putExtra(CaptureService.EXTRA_CODE, res)
                    .putExtra(CaptureService.EXTRA_DATA, data)
                    .putExtra(CaptureService.EXTRA_DELAY, 4000L);
            startForegroundService(i);
            moveTaskToBack(true);
        } else {
            startActivity(new Intent(this, AreaActivity.class));
        }
    }

    private void setBubble(boolean on) {
        Prefs.setB(this, "bubble", on);
        Intent i = new Intent(this, BubbleService.class);
        if (on) {
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(i);
            } else {
                startService(i);
            }
        } else {
            i.setAction(BubbleService.ACTION_STOP);
            startService(i);
        }
    }

    private void refresh() {
        boolean locked = Prefs.locked(this);
        bigText.setText(locked ? "فك القفل" : "تجربة القفل");
        boolean black = Prefs.b(this, "black", false);
        statusLine.setText(locked ? "الشاشة مقفولة دلوقتي"
                : black ? "الشاشة هتسود واللمس يتمنع" : "الشاشة تفضل شغالة، واللمس يتمنع");
        cellVisible.setBackground(black ? null : box(BLUE, 20));
        cellBlack.setBackground(black ? box(BLUE, 20) : null);
        permBanner.setVisibility(Settings.canDrawOverlays(this) ? View.GONE : View.VISIBLE);
        bubbleSwitch.setOnCheckedChangeListener(null);
        bubbleSwitch.setChecked(Prefs.b(this, "bubble", false) && Settings.canDrawOverlays(this));
        bubbleSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton v, boolean on) {
                if (on && !Settings.canDrawOverlays(MainActivity.this)) {
                    Toast.makeText(MainActivity.this, "محتاج إذن الظهور فوق التطبيقات الأول",
                            Toast.LENGTH_LONG).show();
                    v.setChecked(false);
                    startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName())));
                    return;
                }
                setBubble(on);
            }
        });
    }
}
