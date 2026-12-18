package com.mahmoud.touchlock;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** One look for every screen: colors, cards, buttons, switches and text. */
final class Ui {

    static final int BG = 0xFF0B1220;
    static final int CARD = 0xFF141C2B;
    static final int CARD_2 = 0xFF1C2638;
    static final int LINE = 0x22FFFFFF;
    static final int BLUE = 0xFF3B82F6;
    static final int BLUE_DARK = 0xFF2563FF;
    static final int TEXT = Color.WHITE;
    static final int SUB = 0xFF9FB0CC;
    static final int MUTED = 0xFF7C8BA6;
    static final int OK = 0xFF7CD992;
    static final int WARN = 0xFFFFB74D;

    private Ui() {
    }

    static int dp(Context c, int v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    static GradientDrawable round(Context c, int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    static TextView text(Context c, String s, int sp, int color, boolean bold) {
        TextView tv = new TextView(c);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setLineSpacing(0, 1.15f);
        if (bold) {
            tv.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return tv;
    }

    static LinearLayout.LayoutParams full(Context c, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, topDp);
        return lp;
    }

    /** A rounded card; add views to it and it to the page. */
    static LinearLayout card(Context c) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(c, CARD, 18));
        card.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 16));
        return card;
    }

    /** Page title with a back arrow. */
    static LinearLayout topBar(final android.app.Activity a, String title) {
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = text(a, "→", 24, TEXT, true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(round(a, CARD, 14));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                a.finish();
            }
        });
        back.setContentDescription("رجوع");
        bar.addView(back, new LinearLayout.LayoutParams(dp(a, 44), dp(a, 44)));
        TextView t = text(a, title, 22, TEXT, true);
        t.setPadding(dp(a, 12), 0, 0, 0);
        bar.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return bar;
    }

    /** Full-width button. Primary is the blue one; use it once per screen. */
    static Button button(Context c, String label, boolean primary, View.OnClickListener l) {
        Button b = new Button(c);
        b.setAllCaps(false);
        b.setText(label);
        b.setTextSize(15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(TEXT);
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 48));
        b.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        if (primary) {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0xFF4F9BFF, BLUE_DARK});
            g.setCornerRadius(dp(c, 14));
            b.setBackground(g);
        } else {
            GradientDrawable g = round(c, CARD_2, 14);
            g.setStroke(dp(c, 1), LINE);
            b.setBackground(g);
        }
        b.setOnClickListener(l);
        return b;
    }

    static void styleSwitch(Switch s) {
        int[][] states = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(states, new int[]{BLUE, 0xFFB8C2D6}));
        s.setTrackTintList(new ColorStateList(states, new int[]{0x883B82F6, 0x44FFFFFF}));
        s.setTextColor(TEXT);
        s.setTextSize(15);
    }

    /**
     * Android 15+ draws every app behind the status and navigation bars. This pads the
     * page by the bars' size so nothing sits under them.
     */
    static void fitSystemBars(View v) {
        final int l = v.getPaddingLeft(), t = v.getPaddingTop();
        final int r = v.getPaddingRight(), b = v.getPaddingBottom();
        v.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public android.view.WindowInsets onApplyWindowInsets(View view, android.view.WindowInsets in) {
                int il, it, ir, ib;
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets s = in.getInsets(android.view.WindowInsets.Type.systemBars()
                            | android.view.WindowInsets.Type.displayCutout()
                            | android.view.WindowInsets.Type.ime());
                    il = s.left;
                    it = s.top;
                    ir = s.right;
                    ib = s.bottom;
                } else {
                    il = in.getSystemWindowInsetLeft();
                    it = in.getSystemWindowInsetTop();
                    ir = in.getSystemWindowInsetRight();
                    ib = in.getSystemWindowInsetBottom();
                }
                view.setPadding(l + il, t + it, r + ir, b + ib);
                return in;
            }
        });
        v.requestApplyInsets();
    }

    /** "✔ name" in green or "✘ name" in orange. */
    static void status(TextView tv, boolean ok, String okText, String badText) {
        tv.setText(ok ? "✔  " + okText : "✘  " + badText);
        tv.setTextColor(ok ? OK : WARN);
    }
}
