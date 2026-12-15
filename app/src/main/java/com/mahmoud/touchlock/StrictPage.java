package com.mahmoud.touchlock;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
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
 * The "القفل بالشروط" settings page: start a timed strict lock, and the one-time
 * setup checklist (all from the phone's settings, no computer needed).
 */
final class StrictPage {

    private final Activity a;
    private final LinearLayout root;
    private EditText delayInput;
    private EditText minutesInput;
    private TextView strictState;
    private Button strictButton;
    private TextView overlayState;
    private TextView a11yState;
    private TextView batteryState;
    private TextView adminState;
    private Button adminButton;
    private Button removeAdminButton;
    private TextView ownerState;
    private TextView instantInfo;
    private TextView lockCount;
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
        dark.setText("الشاشة متنورش لو داس على الباور (سودا وبأقل إضاءة وتطفي تاني)");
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

        strictState = plain("", 15, Color.WHITE);
        strictButton = button("ابدأ القفل بالشروط", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onStart();
            }
        });

        plain("القفل الفوري بأزرار الصوت", 18, Color.WHITE);
        instantInfo = plain("", 14, 0xFFB0B0B0);

        Switch volLock = new Switch(a);
        volLock.setText("اقفل بالضغط على رفع الصوت كذا مرة ورا بعض (من أي مكان)");
        volLock.setTextColor(Color.WHITE);
        volLock.setChecked(Strict.volumeLockOn(a));
        volLock.setPadding(0, dp(8), 0, dp(8));
        volLock.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton v, boolean on) {
                Prefs.setB(a, Strict.K_VOL_LOCK_ON, on);
                refresh();
            }
        });
        root.addView(volLock);

        lockCount = stepper("عدد الضغطات عشان يقفل", Strict.K_VOL_LOCK_PRESSES,
                Strict.DEFAULT_LOCK_PRESSES, Strict.MIN_LOCK_PRESSES);
        unlockCount = stepper("عدد الضغطات عشان يفتح", Strict.K_VOL_UNLOCK_PRESSES,
                Strict.DEFAULT_UNLOCK_PRESSES, Strict.MIN_UNLOCK_PRESSES);
        button("رجّع العدد للأصل (٥ يقفل، ٣ يفتح)", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Strict.scheduled(a)) {
                    Toast.makeText(a, "مينفعش تغيّر العدد وقت القفل", Toast.LENGTH_LONG).show();
                    return;
                }
                Prefs.get(a).edit()
                        .remove(Strict.K_VOL_LOCK_PRESSES)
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

        a11yState = plain("", 15, 0xFFB0B0B0);
        plain("بتمنع الهوم والإشعارات والإعدادات وقت القفل، وبتطفي الشاشة لو صحيت، وبتقرا رفع الصوت للقفل الفوري. "
                + "في الإعدادات: التطبيقات المثبتة ← قفل اللمس ← شغّلها. "
                + "لو الزرار رمادي: معلومات التطبيق ← ⋮ فوق ← السماح بالإعدادات المقيدة، وارجع جرّب تاني.", 13, 0xFF9E9E9E);
        button("٢. خدمة سهولة الوصول (مهمة)", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                a.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        });

        batteryState = plain("", 15, 0xFFB0B0B0);
        plain("عشان سامسونج متقفلش التطبيق في الخلفية وهو شغال.", 13, 0xFF9E9E9E);
        button("٣. استثناء من توفير البطارية (مهم)", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    a.startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:" + a.getPackageName())));
                } catch (Exception e) {
                    a.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                }
            }
        });

        adminState = plain("", 15, 0xFFB0B0B0);
        plain("اختياري: طريقة تانية لإطفاء الشاشة. وهي مفعّلة لازم تشيلها الأول قبل ما تمسح التطبيق.", 13, 0xFF9E9E9E);
        adminButton = button("٤. مدير الجهاز (اختياري)", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                a.startActivity(new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, Strict.admin(a))
                        .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                "عشان القفل يقدر يطفي الشاشة على طول لو حد داس على الباور."));
            }
        });
        removeAdminButton = button("", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                removeAdmin();
            }
        });
        ownerState = plain("", 13, 0xFF9E9E9E);
        refresh();
    }

    private static boolean accessibilityOn(Context c) {
        String en = Settings.Secure.getString(c.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return en != null && en.toLowerCase().contains(c.getPackageName().toLowerCase());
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
        final int delay = read(delayInput, 0, 0, Strict.MAX_DELAY);
        final int minutes = read(minutesInput, 2, 1, Strict.MAX_MINUTES);
        Prefs.setI(a, Strict.K_DELAY, delay);
        Prefs.setI(a, Strict.K_MINUTES, minutes);

        StringBuilder msg = new StringBuilder();
        msg.append(delay == 0 ? "الموبايل هيتقفل دلوقتي" : "الموبايل هيتقفل بعد " + delay + " دقيقة")
                .append(" لمدة ").append(minutes).append(" دقيقة، ومش هتقدر تفتحه قبل ما المدة تخلص.");
        if (!Strict.isOwner(a) && !accessibilityOn(a)) {
            msg.append("\n\nخدمة سهولة الوصول مش مفعّلة، فزرار الهوم والإشعارات ممكن يطلعوك لحظة.");
        }
        if (Prefs.b(a, Strict.K_DARK, true) && !Strict.canTurnScreenOff(a)) {
            msg.append("\n\nالتطبيق مش هيقدر يطفي الشاشة لما تصحى (فعّل خدمة سهولة الوصول أو مدير الجهاز). "
                    + "هتفضل سودا بأقل إضاءة لحد ما تطفي لوحدها.");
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

    private void removeAdmin() {
        if (Strict.scheduled(a)) {
            Toast.makeText(a, "مينفعش وقت القفل", Toast.LENGTH_LONG).show();
            return;
        }
        DevicePolicyManager dpm = (DevicePolicyManager) a.getSystemService(Context.DEVICE_POLICY_SERVICE);
        try {
            if (Strict.isOwner(a)) {
                dpm.clearDeviceOwnerApp(a.getPackageName());
            } else if (Strict.isAdmin(a)) {
                dpm.removeActiveAdmin(Strict.admin(a));
            }
        } catch (Exception e) {
            Toast.makeText(a, "معرفتش أشيل الصلاحية", Toast.LENGTH_LONG).show();
        }
        refresh();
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
        int lockN = Strict.lockPresses(a);
        int unlockN = Strict.unlockPresses(a);
        lockCount.setText(Strict.ar(lockN));
        unlockCount.setText(Strict.ar(unlockN));
        String how = "بيقفل الشاشة على طول من غير وقت، ومش بيتفتح غير لما تدوس رفع الصوت "
                + Strict.ar(unlockN) + " مرات ورا بعض. ";
        if (Strict.volumeLockOn(a)) {
            how += "تقدر تقفل من أي مكان لما تدوس رفع الصوت " + Strict.ar(lockN)
                    + " مرات ورا بعض والشاشة منورة (محتاج خدمة سهولة الوصول)، "
                    + "أو من الزرار التالت بإطار أصفر في الزرار العائم. ";
        } else {
            how += "القفل بالضغط على الصوت مقفول، فبيتقفل بس من الزرار التالت بإطار أصفر في الزرار العائم. ";
        }
        how += "لو الشاشة طافية دوس باور الأول، الشاشة هتطلع سودا، وبعدها اضغط رفع الصوت.";
        instantInfo.setText(how);
        delayInput.setEnabled(!Strict.scheduled(a));
        minutesInput.setEnabled(!Strict.scheduled(a));

        boolean owner = Strict.isOwner(a);
        boolean admin = Strict.isAdmin(a);
        mark(overlayState, Settings.canDrawOverlays(a), "الظهور فوق التطبيقات");
        mark(a11yState, accessibilityOn(a), "خدمة سهولة الوصول");
        mark(batteryState, Strict.ignoringBattery(a), "مستثنى من توفير البطارية");
        mark(adminState, admin, "مدير الجهاز");
        adminButton.setVisibility(admin ? View.GONE : View.VISIBLE);
        removeAdminButton.setVisibility(admin ? View.VISIBLE : View.GONE);
        removeAdminButton.setText(owner ? "شيل صلاحية Device Owner (لازم قبل ما تمسح التطبيق)"
                : "شيل صلاحية مدير الجهاز (لازم قبل ما تمسح التطبيق)");
        ownerState.setText(owner
                ? "✔ التطبيق كمان Device Owner: القفل كامل (هوم وتطبيقات أخيرة وقايمة الباور مقفولين من النظام)."
                : "متقدم واختياري: التطبيق بيدعم Device Owner بأمر adb لقفل أقوى (الخطوات في README).");
    }
}
