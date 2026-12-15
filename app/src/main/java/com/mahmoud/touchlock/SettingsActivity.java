package com.mahmoud.touchlock;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** One settings category per page; every setting has a looping demo animation. */
public class SettingsActivity extends Activity {

    public static final String EXTRA_CAT = "cat";
    private static final int[] AUTO_MINUTES = {0, 5, 10, 15, 30, 60};
    private static final int[] ALPHAS = {255, 200, 150, 110, 70};

    private LinearLayout root;
    private Button autoButton;
    private Button alphaButton;
    private TextView overlayState;
    private TextView a11yState;
    private StrictPage strictPage;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable strictTick = new Runnable() {
        @Override
        public void run() {
            if (strictPage != null) {
                strictPage.refresh();
                handler.postDelayed(this, 1000L);
            }
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        String cat = getIntent().getStringExtra(EXTRA_CAT);
        if (cat == null) {
            cat = "lock";
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0B1220);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(28));
        scroll.addView(root);

        if ("lock".equals(cat)) {
            head("الشاشة وقت القفل");
            row("black", "شاشة سودا", "الشاشة تفضل شغالة بس تبقى سودا. الزرار الشفاف مش بيغيّر السطوع.", false);
            row("lowBright", "أقل إضاءة ممكنة", "مع الشاشة السودا بس: بيقلل سطوع الشاشة للحد الأدنى.", false);
            row("keepOn", "الشاشة تفضل منورة", "الموبايل مايطفيش لوحده طول ما القفل شغال.", true);
            row("indicator", "علامة إن الوضع مفعل", "شريط صغير فوق بيفكرك إن القفل شغال.", true);
            row("hint", "تلميح طريقة الفك", "جملة تحت على الشاشة بتقولك تفك إزاي.", true);
            row("vibrate", "اهتزاز", "اهتزاز خفيف لما القفل يشتغل أو يتفك.", true);
        } else if ("unlock".equals(cat)) {
            head("طرق الفك");
            row("corner", "ضغط مطول على الركن العلوي", "اضغط ٣ ثواني على الركن العلوي الأيمن والقفل يتفك.", true);
            row("twoFinger", "ضغط مطول بإصبعين", "اضغط بإصبعين ٣ ثواني في أي مكان.", false);
            row("blockKeys", "منع زر الرجوع والتطبيقات", "أزرار الرجوع والتطبيقات الأخيرة ماتشتغلش وقت القفل.", true);
            autoRow();
        } else if ("bubble".equals(cat)) {
            head("الزرار العائم");
            row("bubble", "علامة في حافة الشاشة", "علامة صغيرة بقفل. دوس عليها فتفتح ٣ زراير جنب بعض: قفل أسود، وقفل شفاف، وقفل فوري بإطار أصفر بيتفتح بضغطات رفع الصوت (العدد بتغيره من صفحة القفل بالشروط).", false);
            alphaRow();
        } else if ("strict".equals(cat)) {
            head("القفل بالشروط");
            strictPage = new StrictPage(this, root);
            strictPage.build();
        } else if ("perm".equals(cat)) {
            head("الأذونات والتشغيل");
            permPage();
        } else {
            head("الاختصارات");
            row("volumeShortcut", "اختصار أزرار الصوت", "رفع + خفض الصوت ١.٥ ثانية يقفل ويفك (محتاج خدمة سهولة الوصول).", true);
        }
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (strictPage != null) {
            handler.removeCallbacks(strictTick);
            handler.post(strictTick);
        }
        if (overlayState != null) {
            boolean ok = Settings.canDrawOverlays(this);
            overlayState.setText(ok ? "✔ إذن الظهور فوق التطبيقات: ممنوح"
                    : "✘ إذن الظهور فوق التطبيقات: غير ممنوح (مطلوب للقفل)");
            overlayState.setTextColor(ok ? 0xFF7CD992 : 0xFFFF8A80);
            String en = Settings.Secure.getString(getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            boolean a = en != null && en.toLowerCase().contains(getPackageName().toLowerCase());
            a11yState.setText(a ? "✔ خدمة سهولة الوصول: مفعّلة"
                    : "✘ خدمة سهولة الوصول: غير مفعّلة (اختيارية)");
            a11yState.setTextColor(a ? 0xFF7CD992 : 0xFFFFB74D);
        }
        if (autoButton != null) {
            int m = Prefs.i(this, "autoMinutes", 0);
            autoButton.setText(m == 0 ? "بدون فك تلقائي" : "فك تلقائي بعد " + m + " دقيقة");
        }
        if (alphaButton != null) {
            alphaButton.setText("الشفافية: " + Math.round(Prefs.i(this, "bubbleAlpha", 150) * 100f / 255f)
                    + "% (دوس للتغيير)");
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(strictTick);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void head(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(24);
        tv.setTextColor(Color.WHITE);
        tv.setPadding(0, 0, 0, dp(10));
        root.addView(tv);
    }

    private LinearLayout card(String demoKey, String title, String desc, View control) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundColor(0xFF141C2B);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cp.topMargin = dp(10);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(new DemoView(this, demoKey));
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setPadding(dp(12), 0, 0, 0);
        TextView t1 = new TextView(this);
        t1.setText(title);
        t1.setTextSize(17);
        t1.setTextColor(Color.WHITE);
        TextView t2 = new TextView(this);
        t2.setText(desc);
        t2.setTextSize(13);
        t2.setTextColor(0xFFB0B0B0);
        txt.addView(t1);
        txt.addView(t2);
        top.addView(txt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(top);
        card.addView(control);
        root.addView(card, cp);
        return card;
    }

    private void row(final String key, String title, String desc, boolean def) {
        Switch s = new Switch(this);
        s.setText("تفعيل");
        s.setTextColor(Color.WHITE);
        s.setChecked(Prefs.b(this, key, def));
        s.setPadding(0, dp(8), 0, 0);
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton v, boolean on) {
                Prefs.setB(SettingsActivity.this, key, on);
                if ("bubble".equals(key)) {
                    bubbleToggle(v, on);
                }
            }
        });
        card(key, title, desc, s);
    }

    private void bubbleToggle(CompoundButton v, boolean on) {
        Intent i = new Intent(this, BubbleService.class);
        if (on) {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "محتاج إذن الظهور فوق التطبيقات الأول", Toast.LENGTH_LONG).show();
                Prefs.setB(this, "bubble", false);
                v.setChecked(false);
                return;
            }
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

    private void autoRow() {
        autoButton = new Button(this);
        autoButton.setAllCaps(false);
        autoButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int cur = Prefs.i(SettingsActivity.this, "autoMinutes", 0);
                int idx = 0;
                for (int k = 0; k < AUTO_MINUTES.length; k++) {
                    if (AUTO_MINUTES[k] == cur) {
                        idx = k;
                    }
                }
                idx = (idx + 1) % AUTO_MINUTES.length;
                Prefs.setI(SettingsActivity.this, "autoMinutes", AUTO_MINUTES[idx]);
                onResume();
            }
        });
        card("auto", "الفك التلقائي", "القفل يتفك لوحده بعد المدة اللي تختارها.", autoButton);
    }

    private void alphaRow() {
        alphaButton = new Button(this);
        alphaButton.setAllCaps(false);
        alphaButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int cur = Prefs.i(SettingsActivity.this, "bubbleAlpha", 150);
                int idx = 0;
                for (int k = 0; k < ALPHAS.length; k++) {
                    if (ALPHAS[k] == cur) {
                        idx = k;
                    }
                }
                idx = (idx + 1) % ALPHAS.length;
                Prefs.setI(SettingsActivity.this, "bubbleAlpha", ALPHAS[idx]);
                if (Prefs.b(SettingsActivity.this, "bubble", false)) {
                    Intent i = new Intent(SettingsActivity.this, BubbleService.class)
                            .setAction(BubbleService.ACTION_ALPHA);
                    if (Build.VERSION.SDK_INT >= 26) {
                        startForegroundService(i);
                    } else {
                        startService(i);
                    }
                }
                onResume();
            }
        });
        card("alpha", "شفافية العلامة", "كل ما قلّت النسبة بقت أشفّ. الحجم ثابت.", alphaButton);
    }

    private TextView plain(String t, int sp, int color) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setPadding(0, dp(6), 0, dp(6));
        root.addView(tv);
        return tv;
    }

    private void permPage() {
        overlayState = plain("", 15, 0xFFB0B0B0);
        Button b1 = new Button(this);
        b1.setAllCaps(false);
        b1.setText("إذن الظهور فوق التطبيقات");
        b1.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:" + getPackageName())));
            }
        });
        root.addView(b1);
        a11yState = plain("", 15, 0xFFB0B0B0);
        Button b2 = new Button(this);
        b2.setAllCaps(false);
        b2.setText("خدمة سهولة الوصول (اختصار الصوت ومنع أزرار النظام)");
        b2.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        });
        root.addView(b2);
        plain("طرق التفعيل", 18, Color.WHITE);
        plain("• العلامة اللي في حافة الشاشة (من قسم الزرار العائم).\n"
                + "• بلاطة في القائمة السريعة (اسحب الإشعارات ← عدّل ← اسحب \"قفل اللمس\").\n"
                + "• زرار في الإشعار.\n"
                + "• اختصار أزرار الصوت لو فعّلت خدمة سهولة الوصول.", 14, 0xFFB0B0B0);
        plain("ملاحظات", 18, Color.WHITE);
        plain("• زرار الباور مش ممكن أي تطبيق يلقطه، أندرويد بيعالجه قبل التطبيقات.\n"
                + "• العلامة بتظهر فوق التطبيقات والإعدادات، لكن أندرويد بيخفي الطبقات في شاشات "
                + "الأذونات وبعض شاشات البنوك عمداً.\n"
                + "• أثناء القفل، الإشعارات لسه بتنزل من فوق ومنها تقدر تفك القفل.\n"
                + "• \"الشاشة السودا\" على AMOLED بتوفر بطارية أكتر من تقليل الإضاءة.", 14, 0xFFB0B0B0);
    }
}
