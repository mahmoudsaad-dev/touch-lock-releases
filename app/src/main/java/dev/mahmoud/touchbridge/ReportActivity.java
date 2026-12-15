package dev.mahmoud.touchbridge;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * Repair-check report: everything the app knows about this phone's screen and its own setup,
 * in one readable page the user can send to whoever is repairing the phone.
 */
public class ReportActivity extends Activity {

    private String report = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        // this screen is where the user goes after a crash: it must never be the thing that crashes
        try {
            setContentView(buildUi());
        } catch (Throwable e) {
            CrashLog.record(this, e);
            try {
                setContentView(fallback(e));
            } catch (Throwable ignored) {
                TextView t = new TextView(this);
                t.setText("مقدرتش أفتح التقرير. ابعتلي صورة الشاشة دي.");
                setContentView(t);
            }
        }
    }

    private View fallback(Throwable e) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(0xFF0B1220);
        box.setPadding(dp(14), dp(14), dp(14), dp(10));
        TextView t = new TextView(this);
        t.setText("التقرير وقع وهو بيتفتح. دي التفاصيل:");
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(16);
        box.addView(t);
        TextView d = new TextView(this);
        java.io.StringWriter sw = new java.io.StringWriter();
        e.printStackTrace(new java.io.PrintWriter(sw));
        d.setText(sw.toString());
        d.setTextColor(0xFFFFC9C9);
        d.setTextSize(10);
        d.setTypeface(Typeface.MONOSPACE);
        box.addView(d);
        box.addView(btn("رجوع", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        }));
        return box;
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0B1220);
        root.setPadding(dp(14), dp(14), dp(14), dp(10));

        TextView title = new TextView(this);
        title.setText("تقرير فحص الجهاز");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(18);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        ScrollView sc = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        sc.addView(box);
        TextView body = new TextView(this);
        body.setTextColor(0xFFDCE6F5);
        body.setTextSize(13);
        body.setLineSpacing(dp(3), 1f);
        try {
            body.setText(build());
        } catch (Throwable e) {
            body.setText("مقدرتش أقرأ بيانات الجهاز: " + e);
        }
        box.addView(body);
        root.addView(sc, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        String crash = CrashLog.read(this);
        if (!crash.isEmpty()) {
            TextView c1 = new TextView(this);
            c1.setText("آخر عطل مسجل:\n" + crash);
            c1.setTextColor(0xFFFFC9C9);
            c1.setTextSize(11);
            c1.setTypeface(Typeface.MONOSPACE);
            c1.setPadding(dp(8), dp(8), dp(8), dp(8));
            box.addView(c1);
        }

        String steps = CrashLog.readSteps(this);
        if (!steps.isEmpty()) {
            TextView s1 = new TextView(this);
            s1.setText("آخر خطوات التشغيل:\n" + steps);
            s1.setTextColor(0xFFBFD4EE);
            s1.setTextSize(10);
            s1.setTypeface(Typeface.MONOSPACE);
            s1.setPadding(dp(8), dp(8), dp(8), dp(8));
            box.addView(s1);
        }

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.addView(btn("مشاركة", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                share();
            }
        }));
        bar.addView(btn("نسخ", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copy();
            }
        }));
        bar.addView(btn("سجل الأعطال", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shareCrash();
            }
        }));
        bar.addView(btn("رجوع", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        }));
        root.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return root;
    }

    private void copy() {
        try {
            String all = report + "\n\n--- آخر عطل ---\n" + CrashLog.read(this)
                    + "\n\n--- الخطوات ---\n" + CrashLog.readSteps(this);
            android.content.ClipboardManager cm = (android.content.ClipboardManager)
                    getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("TouchBridge", all));
            Toast.makeText(this, "اتنسخ. الصقه في واتساب.", Toast.LENGTH_SHORT).show();
        } catch (Throwable e) {
            CrashLog.record(this, e);
            Toast.makeText(this, "مقدرتش أنسخ، استخدم مشاركة.", Toast.LENGTH_SHORT).show();
        }
    }

    private String build() {
        StringBuilder sb = new StringBuilder();
        sb.append("تقرير فحص شاشة — TouchBridge\n");
        sb.append("------------------------------\n");
        sb.append("الجهاز: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        sb.append("أندرويد: ").append(Build.VERSION.RELEASE)
                .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        try {
            sb.append("نسخة التطبيق: ").append(getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName).append('\n');
        } catch (Exception ignored) {
            sb.append("نسخة التطبيق: ؟\n");
        }
        sb.append('\n');

        List<Regions.R> list = Regions.load(this);
        sb.append("المناطق المسجلة: ").append(list.size()).append('\n');
        for (Regions.R r : list) {
            sb.append("  • ").append(r.name).append(": من ")
                    .append(pct(r.l)).append("٪ / ").append(pct(r.t)).append("٪ إلى ")
                    .append(pct(r.r)).append("٪ / ").append(pct(r.b)).append("٪\n");
        }
        sb.append('\n');

        String dz = Prefs.s(this, "deadzones", "");
        int dead = DeadZones.count(dz);
        sb.append("نتيجة فاحص المنطقة الميتة: ");
        if (dz.isEmpty()) {
            sb.append("متعملش لسه\n");
        } else if (dead == 0) {
            sb.append("كل الشاشة سجلت لمس\n");
        } else {
            sb.append(dead).append(" خلية ميتة من ")
                    .append(DeadZones.cols(dz) * DeadZones.rows(dz)).append('\n');
            float[] bb = DeadZones.boundingBox(DeadZones.cols(dz), DeadZones.rows(dz),
                    DeadZones.parse(dz));
            if (bb != null) {
                sb.append("  المكان التقريبي: من ").append(pct(bb[0])).append("٪ / ")
                        .append(pct(bb[1])).append("٪ إلى ")
                        .append(pct(bb[2])).append("٪ / ").append(pct(bb[3])).append("٪\n");
            }
        }
        sb.append('\n');

        sb.append("الإعدادات:\n");
        sb.append("  • خدمة إمكانية الوصول: ").append(TouchInjector.ready() ? "شغالة" : "مقفولة").append('\n');
        sb.append("  • إذن الظهور فوق التطبيقات: ")
                .append(canOverlay() ? "مفعل" : "مقفول").append('\n');
        sb.append("  • تصوير الشاشة: ")
                .append(Prefs.b(this, "panelOn", false) ? "شغال" : "مقفول").append('\n');
        sb.append("  • درع اللمس الوهمي: ")
                .append(Prefs.b(this, "shield", false) ? "شغال" : "مقفول").append('\n');
        sb.append("  • قواعد لكل تطبيق: ")
                .append(Prefs.s(this, "appRules", "").isEmpty() ? "مفيش" : "متسجلة").append('\n');
        int macro = Macros.parse(Prefs.s(this, "macro", "")).size();
        sb.append("  • ماكرو متسجل: ").append(macro == 0 ? "مفيش" : macro + " لمسة").append('\n');
        sb.append('\n');

        sb.append("الخلاصة: لو الخلايا الميتة فوق ٢٠٪ من الشاشة، الشاشة محتاجة تغيير.\n");
        report = sb.toString();
        return report;
    }

    private String pct(float v) {
        return String.valueOf(Math.round(v * 100f));
    }

    private boolean canOverlay() {
        try {
            return android.provider.Settings.canDrawOverlays(this);
        } catch (Exception e) {
            return false;
        }
    }

    private void share() {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, "تقرير فحص شاشة — TouchBridge");
            i.putExtra(Intent.EXTRA_TEXT, report);
            startActivity(Intent.createChooser(i, "ابعت التقرير"));
        } catch (Exception e) {
            Toast.makeText(this, "مش قادر أفتح المشاركة", Toast.LENGTH_SHORT).show();
        }
    }

    private void shareCrash() {
        String crash = CrashLog.read(this);
        String steps = CrashLog.readSteps(this);
        if (!steps.isEmpty()) {
            crash = crash + "\n--- آخر الخطوات ---\n" + steps;
        }
        if (crash.isEmpty()) {
            Toast.makeText(this, "مفيش أعطال مسجلة", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, "سجل أعطال TouchBridge");
            i.putExtra(Intent.EXTRA_TEXT, crash);
            startActivity(Intent.createChooser(i, "ابعت سجل الأعطال"));
        } catch (Exception e) {
            Toast.makeText(this, "مش قادر أفتح المشاركة", Toast.LENGTH_SHORT).show();
        }
    }

    private TextView btn(String text, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(14);
        t.setTextColor(0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(12), 0, dp(12));
        t.setOnClickListener(l);
        t.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return t;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
