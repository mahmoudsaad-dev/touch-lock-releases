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
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(28));
        scroll.addView(root);

        if ("lock".equals(cat)) {
            head("شكل القفل");
            row("black", "شاشة سودا", "الشاشة تفضل شغالة بس تبقى سودا.", false);
            row("lowBright", "أقل إضاءة ممكنة", "مع الشاشة السودا بس، السطوع ينزل لأقل حاجة.", false);
            row("keepOn", "الشاشة تفضل منورة", "الموبايل مايطفيش لوحده طول ما القفل شغال.", true);
            row("indicator", "علامة إن الوضع مفعل", "شريط صغير فوق بيفكرك إن القفل شغال.", true);
            row("hint", "تلميح طريقة الفك", "جملة تحت على الشاشة بتقولك تفك إزاي.", true);
            row("vibrate", "اهتزاز", "اهتزاز خفيف لما القفل يشتغل أو يتفك.", true);
        } else if ("unlock".equals(cat)) {
            head("طرق الفك");
            note("الطرق دي بتفتح القفل الأسود والشفاف وتجربة القفل. القفل لمدة محددة مبيتفتحش غير لما المدة تخلص. لازم طريقة واحدة على الأقل تفضل شغالة.");
            method(Unlock.K_VOLUME, "volume", "رفع الصوت كذا مرة",
                    "دوس رفع الصوت " + Strict.ar(Strict.unlockPresses(this)) + " مرات ورا بعض. العدد بيتغير من صفحة القفل بالشروط.");
            method(Unlock.K_CORNER, "corner", "ضغط مطول على الركن العلوي", "اضغط ٣ ثواني على الركن اللي فوق يمين.");
            method(Unlock.K_TWO_FINGER, "twoFinger", "ضغط مطول بإصبعين", "اضغط بإصبعين ٣ ثواني في أي مكان.");
            pinMethod();
            method(Unlock.K_BIO, "bio", "البصمة", Unlock.bioAvailable(this)
                    ? "اضغط مطول على الشاشة ثانية، وبعدين حط صباعك على بصمة الموبايل."
                    : "الموبايل ده مفيهوش بصمة متسجلة، فالطريقة دي مش متاحة.");
            method(Unlock.K_TAPS, "taps", "٤ ضغطات على الركن اللي تحت", "دوس ٤ مرات بسرعة على الركن اللي تحت شمال.");
            method(Unlock.K_SEQ, "volume", "أزرار الصوت بالترتيب", "دوس صوت فوق، وبعدين تحت، وبعدين فوق، في خلال ٣ ثواني.");
            autoRow();
            row("blockKeys", "منع زر الرجوع والتطبيقات", "أزرار الرجوع والتطبيقات الأخيرة ماتشتغلش وقت القفل.", true);
        } else if ("bubble".equals(cat)) {
            head("الزرار العائم");
            row("bubble", "علامة في حافة الشاشة", "دوس على العلامة فيطلع زرارين: الأسود بيقفل بشاشة سودا، والشفاف بيمنع اللمس والفيديو ظاهر. الاتنين بيتفتحوا بالطرق اللي مشغلها في صفحة طرق الفك.", false);
            alphaRow();
        } else if ("strict".equals(cat)) {
            head("القفل بالشروط");
            strictPage = new StrictPage(this, root);
            strictPage.build();
        } else if ("perm".equals(cat)) {
            head("الأذونات والتشغيل");
            permPage();
        }
        setContentView(scroll);
        Ui.fitSystemBars(scroll);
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
        BubbleService.ensure(this);
        if (strictPage != null) {
            handler.removeCallbacks(strictTick);
            handler.post(strictTick);
        }
        if (overlayState != null) {
            boolean ok = Settings.canDrawOverlays(this);
            Ui.status(overlayState, ok, "الظهور فوق التطبيقات: مفعّل",
                    "الظهور فوق التطبيقات: مش مفعّل، والقفل محتاجه");
        }
        if (autoButton != null) {
            int m = Prefs.i(this, "autoMinutes", 0);
            autoButton.setText(m == 0 ? "بدون فك تلقائي (دوس للتغيير)" : "يتفك بعد " + m + " دقيقة (دوس للتغيير)");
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
        root.addView(Ui.topBar(this, text));
    }

    private LinearLayout card(String demoKey, String title, String desc, View control) {
        LinearLayout card = Ui.card(this);
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(new DemoView(this, demoKey));
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setPadding(dp(12), 0, dp(8), 0);
        txt.addView(Ui.text(this, title, 17, Ui.TEXT, true));
        TextView t2 = Ui.text(this, desc, 13, Ui.SUB, false);
        t2.setPadding(0, dp(2), 0, 0);
        txt.addView(t2);
        top.addView(txt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(top);
        if (control instanceof Switch) {
            top.addView(control);
        } else if (control != null) {
            card.addView(control, Ui.full(this, 12));
        }
        root.addView(card, Ui.full(this, 12));
        return card;
    }

    private void row(final String key, String title, String desc, boolean def) {
        Switch s = new Switch(this);
        Ui.styleSwitch(s);
        s.setContentDescription(title);
        s.setChecked(Prefs.b(this, key, def));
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

    private void lastOneToast() {
        Toast.makeText(this, "لازم طريقة فتح واحدة على الأقل تفضل شغالة", Toast.LENGTH_LONG).show();
    }

    /** An unlock way with a switch; the last one that's on can't be turned off. */
    private Switch method(final String key, String demo, String title, String desc) {
        final Switch s = new Switch(this);
        Ui.styleSwitch(s);
        s.setContentDescription(title);
        s.setChecked(Unlock.on(this, key));
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton v, boolean on) {
                if (!on && Unlock.isLastOne(SettingsActivity.this, key)) {
                    lastOneToast();
                    v.setChecked(true);
                    return;
                }
                if (on && Unlock.K_BIO.equals(key) && !Unlock.bioAvailable(SettingsActivity.this)) {
                    Toast.makeText(SettingsActivity.this, "سجّل بصمة في إعدادات الموبايل الأول", Toast.LENGTH_LONG).show();
                    v.setChecked(false);
                    return;
                }
                if (on && Unlock.K_PIN.equals(key) && Unlock.pinCode(SettingsActivity.this).length() < 4) {
                    v.setChecked(false);
                    askPin(true);
                    return;
                }
                Prefs.setB(SettingsActivity.this, key, on);
            }
        });
        card(demo, title, desc, s);
        return s;
    }

    private Switch pinSwitch;

    private void pinMethod() {
        pinSwitch = method(Unlock.K_PIN, "pin", "رقم سري على الشاشة",
                "اضغط مطول على الشاشة ثانية فتطلع لوحة أرقام، واكتب رقمك.");
        LinearLayout card = (LinearLayout) root.getChildAt(root.getChildCount() - 1);
        card.addView(Ui.button(this, "غيّر الرقم السري", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askPin(false);
            }
        }), Ui.full(this, 12));
    }

    /** Asks for a new PIN (4 to 8 digits), twice; turnOn switches the way on after. */
    private void askPin(final boolean turnOn) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        final android.widget.EditText first = pinField("الرقم السري (من ٤ لـ٨ أرقام)");
        final android.widget.EditText second = pinField("اكتبه تاني");
        box.addView(first);
        box.addView(second);
        new android.app.AlertDialog.Builder(this)
                .setTitle("الرقم السري لفتح القفل")
                .setView(box)
                .setPositiveButton("حفظ", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        String a = first.getText().toString().trim();
                        String b = second.getText().toString().trim();
                        if (a.length() < 4 || a.length() > 8 || !a.matches("[0-9]+")) {
                            Toast.makeText(SettingsActivity.this, "الرقم لازم يكون من ٤ لـ٨ أرقام", Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (!a.equals(b)) {
                            Toast.makeText(SettingsActivity.this, "الرقمين مش زي بعض", Toast.LENGTH_LONG).show();
                            return;
                        }
                        Unlock.setPinCode(SettingsActivity.this, a);
                        Toast.makeText(SettingsActivity.this, "اتحفظ الرقم السري", Toast.LENGTH_SHORT).show();
                        if (turnOn) {
                            Prefs.setB(SettingsActivity.this, Unlock.K_PIN, true);
                            if (pinSwitch != null) {
                                pinSwitch.setChecked(true);
                            }
                        }
                    }
                })
                .setNegativeButton("رجوع", null)
                .show();
    }

    private android.widget.EditText pinField(String hint) {
        android.widget.EditText e = new android.widget.EditText(this);
        e.setHint(hint);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(8)});
        return e;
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
        autoButton = Ui.button(this, "", false, new View.OnClickListener() {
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
                if (AUTO_MINUTES[idx] == 0 && Unlock.isLastOne(SettingsActivity.this, Unlock.K_AUTO)) {
                    idx = 1;
                    lastOneToast();
                }
                Prefs.setI(SettingsActivity.this, "autoMinutes", AUTO_MINUTES[idx]);
                onResume();
            }
        });
        card("auto", "فتح تلقائي بعد مدة", "القفل يتفتح لوحده بعد المدة اللي تختارها.", autoButton);
    }

    private void alphaRow() {
        alphaButton = Ui.button(this, "", false, new View.OnClickListener() {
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
        card("alpha", "شفافية العلامة", "كل ما النسبة تقل العلامة تبقى أشف.", alphaButton);
    }

    private void note(String t) {
        TextView tv = Ui.text(this, t, 14, Ui.SUB, false);
        tv.setPadding(0, dp(12), 0, 0);
        root.addView(tv);
    }

    private LinearLayout section(String title) {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, title, 17, Ui.TEXT, true));
        root.addView(card, Ui.full(this, 12));
        return card;
    }

    private void permPage() {
        LinearLayout perm = section("الإذن المطلوب");
        overlayState = Ui.text(this, "", 15, Ui.SUB, false);
        overlayState.setPadding(0, dp(8), 0, 0);
        perm.addView(overlayState);
        perm.addView(Ui.button(this, "افتح إذن الظهور فوق التطبيقات", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:" + getPackageName())));
            }
        }), Ui.full(this, 12));

        LinearLayout ways = section("تقفل منين");
        TextView w = Ui.text(this, "• الزرار العائم على جنب الشاشة.\n"
                + "• بلاطة \"قفل اللمس\" في القائمة السريعة (اسحب الإشعارات ← تعديل ← اسحبها).\n"
                + "• الزرار اللي في الإشعار.", 14, Ui.SUB, false);
        w.setPadding(0, dp(8), 0, 0);
        ways.addView(w);

        LinearLayout notes = section("ملاحظات");
        TextView n = Ui.text(this, "• أندرويد بيخفي العلامة في شاشات الأذونات وبعض شاشات البنوك.\n"
                + "• في القفل الشفاف الإشعارات بتنزل عادي، ومنها تقدر تفك القفل.", 14, Ui.SUB, false);
        n.setPadding(0, dp(8), 0, 0);
        notes.addView(n);
    }
}
