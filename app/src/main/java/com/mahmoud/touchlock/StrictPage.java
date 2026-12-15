package com.mahmoud.touchlock;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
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
    private boolean waitingPin;
    private TextView instantInfo;
    private TextView unlockCount;

    StrictPage(Activity a, LinearLayout root) {
        this.a = a;
        this.root = root;
    }

    private int dp(int v) {
        return (int) (v * a.getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView plain(String t, int sp, int color) {
        TextView tv = new TextView(a);
        tv.setText(t);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setPadding(0, dp(6), 0, dp(6));
        root.addView(tv);
        return tv;
    }

    private Button button(String t, View.OnClickListener l) {
        Button b = new Button(a);
        b.setAllCaps(false);
        b.setText(t);
        b.setOnClickListener(l);
        root.addView(b);
        return b;
    }

    private EditText number(String label, int value) {
        plain(label, 15, Color.WHITE);
        EditText e = new EditText(a);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setText(String.valueOf(value));
        e.setTextColor(Color.WHITE);
        e.setSelectAllOnFocus(true);
        root.addView(e);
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
        plain(label, 15, Color.WHITE);
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final TextView value = new TextView(a);
        value.setTextSize(20);
        value.setTextColor(Color.WHITE);
        value.setPadding(dp(16), 0, dp(16), 0);
        Button minus = new Button(a);
        minus.setText("−");
        Button plus = new Button(a);
        plus.setText("+");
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
        plus.setId(1);
        minus.setId(2);
        minus.setOnClickListener(l);
        plus.setOnClickListener(l);
        row.addView(minus);
        row.addView(value);
        row.addView(plus);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        root.addView(row);
        return value;
    }

    void build() {
        plain("الموبايل يتقفل ومفيش أي طريقة تفتحه لحد ما المدة تخلص، "
                + "لا الركن ولا الإشعار ولا أزرار الصوت. تقدر تخليه يبدأ فورًا أو بعد شوية.", 14, 0xFFB0B0B0);
        delayInput = number("يبدأ بعد كام دقيقة (0 = فورًا)", Prefs.i(a, Strict.K_DELAY, 0));
        minutesInput = number("يفضل مقفول كام دقيقة", Prefs.i(a, Strict.K_MINUTES, 2));

        Switch dark = new Switch(a);
        dark.setText("الشاشة تفضل سودا وبأقل إضاءة لو داس على الباور");
        dark.setTextColor(Color.WHITE);
        dark.setChecked(Prefs.b(a, Strict.K_DARK, true));
        dark.setPadding(0, dp(8), 0, dp(8));
        dark.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton v, boolean on) {
                Prefs.setB(a, Strict.K_DARK, on);
            }
        });
        root.addView(dark);

        Switch pin = new Switch(a);
        pin.setText("ثبّت الشاشة السودا (يمنع الإشعارات والهوم). أندرويد هيسألك توافق كل مرة تقفل");
        pin.setTextColor(Color.WHITE);
        pin.setChecked(Prefs.b(a, Strict.K_PIN, true));
        pin.setPadding(0, dp(8), 0, dp(8));
        pin.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton v, boolean on) {
                Prefs.setB(a, Strict.K_PIN, on);
            }
        });
        root.addView(pin);

        strictState = plain("", 15, Color.WHITE);
        strictButton = button("ابدأ القفل بالشروط", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onStart();
            }
        });

        plain("القفل الفوري من الزرار العائم", 18, Color.WHITE);
        instantInfo = plain("", 14, 0xFFB0B0B0);

        unlockCount = stepper("عدد الضغطات عشان يفتح", Strict.K_VOL_UNLOCK_PRESSES,
                Strict.DEFAULT_UNLOCK_PRESSES, Strict.MIN_UNLOCK_PRESSES);
        button("رجّع العدد للأصل (٣ ضغطات)", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Strict.scheduled(a)) {
                    Toast.makeText(a, "مينفعش تغيّر العدد وقت القفل", Toast.LENGTH_LONG).show();
                    return;
                }
                Prefs.get(a).edit()
                        .remove(Strict.K_VOL_UNLOCK_PRESSES)
                        .apply();
                refresh();
            }
        });

        plain("تجهيز القفل (مرة واحدة)", 18, Color.WHITE);
        plain("كله من إعدادات الموبايل، من غير كمبيوتر. دوس كل زرار وفعّل الصلاحية، وارجع هنا.", 14, 0xFFB0B0B0);

        overlayState = plain("", 15, 0xFFB0B0B0);
        button("١. الظهور فوق التطبيقات (لازم)", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + a.getPackageName())));
            }
        });

        batteryState = plain("", 15, 0xFFB0B0B0);
        plain("عشان سامسونج متقفلش التطبيق في الخلفية وهو شغال.", 13, 0xFF9E9E9E);
        plain("في القايمة اللي هتفتح: اختار \"كل التطبيقات\"، دوّر على قفل اللمس، واختار \"عدم التحسين\".", 13, 0xFF9E9E9E);
        button("٢. استثناء من توفير البطارية (مهم)", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                a.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            }
        });

        pinState = plain("", 15, 0xFFB0B0B0);
        plain("عشان الإشعارات والهوم يتقفلوا وقت القفل. شغّل \"تثبيت النوافذ\" (ممكن تلاقيه في الأمان والخصوصية ← إعدادات أمان تانية).", 13, 0xFF9E9E9E);
        button("٣. تثبيت النوافذ (للإشعارات والهوم)", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                waitingPin = true;
                Strict.openPinSettings(a);
            }
        });

        plain("٤. (اختياري) الرقم السري قبل فك التثبيت", 15, 0xFFB0B0B0);
        plain("أي حد يقدر يفك تثبيت الشاشة السودا بالسحب لفوق ومسك، والتطبيق مش بيقدر يمنع ده. "
                + "لو شغّلت \"اطلب رقم سري قبل فك التثبيت\" في نفس شاشة تثبيت النوافذ، محدش هيفكه من غير رقم الموبايل السري. "
                + "ساعتها بعد ضغطات رفع الصوت الموبايل هيطلب رقمك السري عشان يفتح.", 13, 0xFF9E9E9E);
        button("افتح إعدادات التثبيت", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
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
        tv.setText((ok ? "✔ " : "✘ ") + name + (ok ? ": مفعّل" : ": مش مفعّل"));
        tv.setTextColor(ok ? 0xFF7CD992 : 0xFFFFB74D);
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
        if (Prefs.b(a, Strict.K_PIN, true)) {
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
            strictButton.setText("ابدأ القفل بالشروط");
        }
        int unlockN = Strict.unlockPresses(a);
        unlockCount.setText(Strict.ar(unlockN));
        instantInfo.setText("في الزرار العائم فيه زرار تالت بإطار أصفر: بيقفل الشاشة على طول من غير وقت، "
                + "ومش بيتفتح غير لما تدوس رفع الصوت " + Strict.ar(unlockN) + " مرات ورا بعض. "
                + "لو الشاشة طافية دوس باور الأول، الشاشة هتطلع سودا، وبعدها اضغط رفع الصوت.");
        delayInput.setEnabled(!Strict.scheduled(a));
        minutesInput.setEnabled(!Strict.scheduled(a));

        mark(overlayState, Settings.canDrawOverlays(a), "الظهور فوق التطبيقات");
        mark(batteryState, Strict.ignoringBattery(a), "مستثنى من توفير البطارية");
        boolean pinOk = Strict.pinReady(a);
        mark(pinState, pinOk, "تثبيت النوافذ");
        if (waitingPin && pinOk) {
            waitingPin = false;
            Toast.makeText(a, "✔ تثبيت النوافذ شغال", Toast.LENGTH_SHORT).show();
        }
    }
}
