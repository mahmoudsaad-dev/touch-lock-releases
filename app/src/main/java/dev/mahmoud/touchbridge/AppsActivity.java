package dev.mahmoud.touchbridge;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** Show or hide the panel per app. */
public class AppsActivity extends Activity {

    private LinearLayout list;
    private TextView current;

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable box(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0B1220);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(26), dp(18), dp(28));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("إعدادات لكل تطبيق");
        title.setTextSize(22);
        title.setTextColor(Color.WHITE);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("اللوحة تظهر أو تختفي لوحدها حسب التطبيق اللي قدامك.");
        sub.setTextSize(12);
        sub.setTextColor(0xFF8FA0BC);
        sub.setPadding(0, dp(4), 0, dp(10));
        root.addView(sub);

        current = new TextView(this);
        current.setTextSize(12);
        current.setTextColor(0xFF9FE3B0);
        current.setPadding(dp(10), dp(10), dp(10), dp(10));
        current.setBackground(box(0xFF141C2B, 12));
        root.addView(current);

        LinearLayout addRow = new LinearLayout(this);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        addRow.setPadding(0, dp(10), 0, 0);
        addRow.addView(btn("أضف (يظهر)", 0xFF2563FF, 1), lp(1));
        addRow.addView(btn("أضف (يختفي)", 0xFF2A3550, 0), lp(1));
        root.addView(addRow);

        LinearLayout manual = new LinearLayout(this);
        manual.setOrientation(LinearLayout.HORIZONTAL);
        manual.setPadding(0, dp(8), 0, 0);
        final EditText input = new EditText(this);
        input.setHint("اسم الحزمة، مثال: com.android.chrome");
        input.setTextSize(12);
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(0xFF6F7F99);
        input.setSingleLine(true);
        manual.addView(input, new LinearLayout.LayoutParams(0, dp(48), 1f));
        manual.addView(btn("أضف", 0xFF2A3550, 1), new LinearLayout.LayoutParams(dp(80), dp(48)));
        final TextView btnAdd = (TextView) manual.getChildAt(1);
        btnAdd.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String pkg = input.getText().toString().trim();
                if (pkg.isEmpty()) {
                    Toast.makeText(AppsActivity.this, "اكتب اسم الحزمة", Toast.LENGTH_SHORT).show();
                    return;
                }
                setRule(pkg, 1);
                input.setText("");
                rebuild();
            }
        });
        root.addView(manual);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(12), 0, 0);
        root.addView(list);

        setContentView(scroll);
        rebuild();
    }

    private LinearLayout.LayoutParams lp(int weight) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(46), weight);
        p.leftMargin = dp(4);
        p.rightMargin = dp(4);
        return p;
    }

    private TextView btn(String text, int color, final int show) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setBackground(box(color, 12));
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String pkg = TouchInjector.foreground();
                if (pkg == null || pkg.isEmpty()) {
                    Toast.makeText(AppsActivity.this,
                            "مش عارف التطبيق اللي قدامك. شغّل خدمة إمكانية الوصول الأول.",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                if (pkg.equals(getPackageName())) {
                    Toast.makeText(AppsActivity.this, "ده التطبيق نفسه", Toast.LENGTH_SHORT).show();
                    return;
                }
                setRule(pkg, show);
                rebuild();
            }
        });
        return t;
    }

    private void rebuild() {
        current.setText("التطبيق اللي قدامك: "
                + (TouchInjector.foreground().isEmpty() ? "مش معروف" : TouchInjector.foreground()));
        list.removeAllViews();
        String rules = Prefs.s(this, "appRules", "");
        if (rules.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("مفيش قواعد. لو مفيش قاعدة، اللوحة بتتبع الإعداد الافتراضي.");
            empty.setTextSize(12);
            empty.setTextColor(0xFF6F7F99);
            list.addView(empty);
            return;
        }
        for (String part : rules.split(";")) {
            if (part.isEmpty()) {
                continue;
            }
            String[] f = part.split("=");
            if (f.length != 2) {
                continue;
            }
            final String pkg = f[0];
            final boolean show = "1".equals(f[1]);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(box(0xFF141C2B, 12));
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            TextView t = new TextView(this);
            t.setText(pkg + (show ? "  (تظهر)" : "  (تختفي)"));
            t.setTextSize(12);
            t.setTextColor(Color.WHITE);
            t.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            row.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            Switch sw = new Switch(this);
            sw.setChecked(show);
            sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton v, boolean on) {
                    setRule(pkg, on ? 1 : 0);
                    rebuild();
                }
            });
            row.addView(sw);
            TextView del = new TextView(this);
            del.setText("حذف");
            del.setTextSize(12);
            del.setTextColor(0xFFFF8A8A);
            del.setPadding(dp(10), dp(6), dp(4), dp(6));
            del.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    removeRule(pkg);
                    rebuild();
                }
            });
            row.addView(del);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            p.topMargin = dp(8);
            list.addView(row, p);
        }
    }

    private void setRule(String pkg, int value) {
        String rules = Prefs.s(this, "appRules", "");
        StringBuilder sb = new StringBuilder();
        for (String part : rules.split(";")) {
            if (part.isEmpty()) {
                continue;
            }
            String[] f = part.split("=");
            if (f.length == 2 && !f[0].equals(pkg)) {
                sb.append(part).append(';');
            }
        }
        sb.append(pkg).append('=').append(value);
        Prefs.setS(this, "appRules", sb.toString());
    }

    private void removeRule(String pkg) {
        String rules = Prefs.s(this, "appRules", "");
        StringBuilder sb = new StringBuilder();
        for (String part : rules.split(";")) {
            if (part.isEmpty()) {
                continue;
            }
            String[] f = part.split("=");
            if (f.length == 2 && !f[0].equals(pkg)) {
                if (sb.length() > 0) {
                    sb.append(';');
                }
                sb.append(part);
            }
        }
        Prefs.setS(this, "appRules", sb.toString());
    }
}
