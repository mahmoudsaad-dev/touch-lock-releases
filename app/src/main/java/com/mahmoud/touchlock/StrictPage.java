package com.mahmoud.touchlock;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * The "القفل بالشروط" settings page: start a timed strict lock, the instant
 * lock's unlock count, and the one-time setup checklist (overlay and battery).
 */
final class StrictPage {

    static final String EXTRA_ASK_INSTANT = "askPinInstant";

    private final Activity a;
    private final LinearLayout root;
    private EditText delayInput;
    private EditText minutesInput;
    private TextView strictState;
    private Button strictButton;
    private TextView overlayState;
    private TextView batteryState;
    private TextView pinState;
    private TextView pinNote;
    private Button pinButton;
    private boolean waitingPin;
    private TextView instantInfo;
    private TextView unlockCount;
    private LinearLayout box;

    StrictPage(Activity a, LinearLayout root) {
        this.a = a;
        this.root = root;
    }

    private int dp(int v) {
        return (int) (v * a.getResources().getDisplayMetrics().density + 0.5f);
    }

    /** Starts a new rounded card with a title; the helpers below add into it. */
    private void section(String title) {
        box = Ui.card(a);
        box.addView(Ui.text(a, title, 18, Ui.TEXT, true));
        root.addView(box, Ui.full(a, 12));
    }

    private TextView plain(String t, int sp, int color) {
        TextView tv = Ui.text(a, t, sp, color, false);
        tv.setPadding(0, dp(8), 0, 0);
        box.addView(tv);
        return tv;
    }

    private Button button(String t, boolean primary, View.OnClickListener l) {
        Button b = Ui.button(a, t, primary, l);
        box.addView(b, Ui.full(a, 10));
        return b;
    }

    private Switch toggle(String label, final String key) {
        return toggle(label, key, true);
    }

    private Switch toggle(String label, final String key, boolean def) {
        Switch sw = new Switch(a);
        Ui.styleSwitch(sw);
        sw.setText(label);
        sw.setChecked(Prefs.b(a, key, def));
        sw.setPadding(0, dp(12), 0, 0);
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton v, boolean on) {
                Prefs.setB(a, key, on);
                if (pinButton != null) {
                    refresh();
                }
            }
        });
        box.addView(sw);
        return sw;
    }

    private EditText number(String label, int value) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, 0);
        row.addView(Ui.text(a, label, 15, Ui.TEXT, false),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        EditText e = new EditText(a);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setText(String.valueOf(value));
        e.setTextColor(Ui.TEXT);
        e.setTextSize(18);
        e.setGravity(android.view.Gravity.CENTER);
        e.setSelectAllOnFocus(true);
        e.setBackground(Ui.round(a, Ui.CARD_2, 12));
        e.setPadding(dp(8), dp(8), dp(8), dp(8));
        row.addView(e, new LinearLayout.LayoutParams(dp(84), LinearLayout.LayoutParams.WRAP_CONTENT));
        box.addView(row);
        return e;
    }

    private int read(EditText e, int def, int min, int max) {
        int v = def;
        try {
            v = Integer.parseInt(e.getText().toString().trim());
        } catch (NumberFormatException ignored) {
        }
        v = Math.max(min, Math.min(max, v));
        e.setText(String.valueOf(v));
        return v;
    }

    /** A row with a label, the number, and − / + buttons that save to prefs. */
    private TextView stepper(String label, final String key, final int def, final int min) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, 0);
        row.addView(Ui.text(a, label, 15, Ui.TEXT, false),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        final TextView value = Ui.text(a, "", 20, Ui.TEXT, true);
        value.setGravity(android.view.Gravity.CENTER);
        View.OnClickListener l = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Strict.scheduled(a)) {
                    Toast.makeText(a, "مينفعش تغيّر العدد وقت القفل", Toast.LENGTH_LONG).show();
                    return;
                }
                int n = Prefs.i(a, key, def) + (v.getId() == 1 ? 1 : -1);
                n = Math.max(min, Math.min(Strict.MAX_PRESSES, n));
                Prefs.setI(a, key, n);
                refresh();
            }
        };
        TextView minus = round("−", l);
        minus.setId(2);
        minus.setContentDescription("أقل");
        TextView plus = round("+", l);
        plus.setId(1);
        plus.setContentDescription("أكتر");
        row.addView(minus, new LinearLayout.LayoutParams(dp(44), dp(44)));
        row.addView(value, new LinearLayout.LayoutParams(dp(44), LinearLayout.LayoutParams.WRAP_CONTENT));
        row.addView(plus, new LinearLayout.LayoutParams(dp(44), dp(44)));
        box.addView(row);
        return value;
    }

    private TextView round(String t, View.OnClickListener l) {
        TextView b = Ui.text(a, t, 22, Ui.TEXT, true);
        b.setGravity(android.view.Gravity.CENTER);
        android.graphics.drawable.GradientDrawable g = Ui.round(a, Ui.CARD_2, 22);
        g.setStroke(dp(1), Ui.LINE);
        b.setBackground(g);
        b.setOnClickListener(l);
        return b;
    }

    void build() {
        section("قفل لمدة محددة");
        plain("الموبايل يتقفل ومفيش أي طريقة تفتحه لحد ما المدة تخلص. "
                + "تقدر تخليه يبدأ دلوقتي أو بعد شوية.", 14, Ui.SUB);
        delayInput = number("يبدأ بعد كام دقيقة (0 = دلوقتي)", Prefs.i(a, Strict.K_DELAY, 0));
        minutesInput = number("يفضل مقفول كام دقيقة", Prefs.i(a, Strict.K_MINUTES, 2));
        toggle("لو داس على الباور الشاشة تطلع سودا وبأقل إضاءة", Strict.K_DARK);
        toggle("ثبّت الشاشة عشان الإشعارات والهوم يتقفلوا", Strict.K_PIN, false);
        strictState = plain("", 15, Ui.TEXT);
        strictButton = button("ابدأ القفل", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onStart();
            }
        });

        section("فتح قفل الزرار العائم");
        instantInfo = plain("", 14, Ui.SUB);
        unlockCount = stepper("عدد ضغطات رفع الصوت عشان يفتح (للزرارين)", Strict.K_VOL_UNLOCK_PRESSES,
                Strict.DEFAULT_UNLOCK_PRESSES, Strict.MIN_UNLOCK_PRESSES);

        section("تجهيز القفل (مرة واحدة)");
        plain("دوس كل زرار وفعّل اللي بيطلبه، وارجع هنا. العلامة هتبقى ✔ لما يتفعل.", 14, Ui.SUB);

        overlayState = plain("", 15, Ui.SUB);
        button("١. الظهور فوق التطبيقات (لازم)", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + a.getPackageName())));
            }
        });

        batteryState = plain("", 15, Ui.SUB);
        plain("عشان الموبايل ميقفلش التطبيق في الخلفية. اختار \"كل التطبيقات\"، دوّر على قفل اللمس، واختار \"عدم التحسين\".", 13, Ui.MUTED);
        button("٢. استثناء من توفير البطارية", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                a.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            }
        });

        pinState = plain("", 15, Ui.SUB);
        pinNote = plain("عشان الإشعارات والهوم يتقفلوا. ممكن تلاقيه في الأمان والخصوصية ← إعدادات أمان تانية. "
                + "ولو بعد الفتح طلب رقم سري، اقفل \"اطلب رقم سري قبل فك التثبيت\" من نفس المكان.", 13, Ui.MUTED);
        pinButton = button("٣. تثبيت النوافذ", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                waitingPin = true;
                Strict.openPinSettings(a);
            }
        });

        refresh();

        if (a.getIntent().getBooleanExtra(EXTRA_ASK_INSTANT, false)) {
            a.getIntent().removeExtra(EXTRA_ASK_INSTANT);
            askPin(new Runnable() {
                @Override
                public void run() {
                    Toast.makeText(a, "مقفول. " + Strict.unlockHint(a), Toast.LENGTH_LONG).show();
                    Strict.lockNowUntilVolume(a);
                }
            });
        }
    }

    /**
     * The phone's app pinning looks off: say why it's needed and open the
     * setting. "كمّل القفل" locks anyway (pinning may still work if the
     * phone just won't report its setting).
     */
    private void askPin(final Runnable lockAnyway) {
        new AlertDialog.Builder(a)
                .setTitle("شغّل تثبيت النوافذ")
                .setMessage("عشان الإشعارات والهوم يتقفلوا وقت القفل، التطبيق محتاج \"تثبيت النوافذ\" يكون شغال في إعدادات الموبايل. "
                        + "دوس \"افتح الإعدادات\"، شغّله، وارجع هنا.")
                .setPositiveButton("افتح الإعدادات", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        waitingPin = true;
                        Strict.openPinSettings(a);
                    }
                })
                .setNeutralButton("كمّل القفل", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        lockAnyway.run();
                    }
                })
                .setNegativeButton("رجوع", null)
                .show();
    }

    private void mark(TextView tv, boolean ok, String name) {
        Ui.status(tv, ok, name + ": مفعّل", name + ": مش مفعّل");
    }

    private void onStart() {
        if (Strict.pending(a)) {
            a.startService(new Intent(a, StrictService.class).setAction(StrictService.ACTION_CANCEL));
            refresh();
            return;
        }
        if (Strict.active(a)) {
            Strict.launchActivity(a);
            return;
        }
        if (!Settings.canDrawOverlays(a)) {
            Toast.makeText(a, "محتاج إذن الظهور فوق التطبيقات الأول", Toast.LENGTH_LONG).show();
            a.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + a.getPackageName())));
            return;
        }
        if (Strict.pinNeedsSetup(a)) {
            askPin(new Runnable() {
                @Override
                public void run() {
                    confirmStart();
                }
            });
            return;
        }
        confirmStart();
    }

    private void confirmStart() {
        final int delay = read(delayInput, 0, 0, Strict.MAX_DELAY);
        final int minutes = read(minutesInput, 2, 1, Strict.MAX_MINUTES);
        Prefs.setI(a, Strict.K_DELAY, delay);
        Prefs.setI(a, Strict.K_MINUTES, minutes);

        StringBuilder msg = new StringBuilder();
        msg.append(delay == 0 ? "الموبايل هيتقفل دلوقتي" : "الموبايل هيتقفل بعد " + delay + " دقيقة")
                .append(" لمدة ").append(minutes).append(" دقيقة، ومش هتقدر تفتحه قبل ما المدة تخلص.");
        if (Strict.pinOn(a)) {
            msg.append("\n\nأندرويد هيسألك تثبّت التطبيق: دوس موافق عشان الإشعارات والهوم يتقفلوا.");
        } else {
            msg.append("\n\nزرار الهوم والإشعارات ممكن يطلعوك لحظة، والقفل بيرجعك على طول.");
        }
        if (Prefs.b(a, Strict.K_DARK, true)) {
            msg.append("\n\nلو دوست باور الشاشة هتطلع سودا بأقل إضاءة لحد ما تطفي لوحدها.");
        }
        msg.append("\n\nلو حصل طارئ: ريستارت إجباري (باور + خفض الصوت مع بعض ٧ ثواني) بيلغي القفل.");

        new AlertDialog.Builder(a)
                .setTitle("تأكيد القفل")
                .setMessage(msg.toString())
                .setPositiveButton("اقفل", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        Strict.schedule(a, delay, minutes);
                        a.startService(new Intent(a, StrictService.class)
                                .setAction(StrictService.ACTION_START));
                        refresh();
                    }
                })
                .setNegativeButton("رجوع", null)
                .show();
    }

    void refresh() {
        if (strictButton == null) {
            return;
        }
        strictState.setVisibility(View.VISIBLE);
        if (Strict.pending(a)) {
            strictState.setText("⏳ القفل هيبدأ الساعة " + Strict.clock(a, Strict.startWall(a))
                    + " ويفضل لحد " + Strict.clock(a, Strict.untilWall(a)));
            strictButton.setText("إلغاء قبل ما يبدأ");
        } else if (Strict.active(a)) {
            strictState.setText(Strict.volumeMode(a)
                    ? "🔒 مقفول، " + Strict.unlockHint(a)
                    : "🔒 مقفول لحد " + Strict.clock(a, Strict.untilWall(a)));
            strictButton.setText("مقفول");
        } else {
            strictState.setText("");
            strictState.setVisibility(View.GONE);
            strictButton.setText("ابدأ القفل");
        }
        int unlockN = Strict.unlockPresses(a);
        unlockCount.setText(Strict.ar(unlockN));
        instantInfo.setText("القفل الأسود والشفاف بيتفتحوا بالطرق اللي مشغلها في صفحة \"طرق الفك\". "
                + Unlock.hint(a) + ". لو الشاشة طافية دوس باور الأول.");
        delayInput.setEnabled(!Strict.scheduled(a));
        minutesInput.setEnabled(!Strict.scheduled(a));

        mark(overlayState, Settings.canDrawOverlays(a), "الظهور فوق التطبيقات");
        mark(batteryState, Strict.ignoringBattery(a), "مستثنى من توفير البطارية");
        boolean pinOk = Strict.pinReady(a);
        mark(pinState, pinOk, "تثبيت النوافذ");
        // Screen pinning is off unless the user turns it on; hide its setup until then.
        int pinVis = Strict.pinOn(a) ? View.VISIBLE : View.GONE;
        pinState.setVisibility(pinVis);
        pinNote.setVisibility(pinVis);
        pinButton.setVisibility(pinVis);
        if (waitingPin && pinOk) {
            waitingPin = false;
            Toast.makeText(a, "✔ تثبيت النوافذ شغال", Toast.LENGTH_SHORT).show();
        }
    }
}
