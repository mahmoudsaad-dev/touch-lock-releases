package com.mahmoud.touchlock;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The number pad (and fingerprint button) that shows on the lock after a long press. */
final class PinPad extends LinearLayout {

    interface Listener {
        void onOpen();

        void onFingerprint();

        void onClose();
    }

    private static final int MAX_WRONG = 5;
    private static final long WAIT_MS = 30000L;
    private static final long IDLE_MS = 30000L;
    private static int wrong;
    private static long waitUntil;

    private final Listener listener;
    private final StringBuilder typed = new StringBuilder();
    private final TextView dots;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable idle = new Runnable() {
        @Override
        public void run() {
            listener.onClose();
        }
    };

    PinPad(Context c, Listener l) {
        super(c);
        listener = l;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        setBackground(Ui.round(c, 0xF0141C2B, 24));
        int p = Ui.dp(c, 18);
        setPadding(p, p, p, p);
        setClickable(true);

        boolean pin = Unlock.on(c, Unlock.K_PIN);
        boolean bio = Unlock.on(c, Unlock.K_BIO);
        TextView title = Ui.text(c, pin ? "اكتب الرقم السري" : "افتح بالبصمة", 18, Ui.TEXT, true);
        title.setGravity(Gravity.CENTER);
        addView(title);
        dots = Ui.text(c, "", 26, Ui.TEXT, true);
        dots.setGravity(Gravity.CENTER);
        dots.setMinHeight(Ui.dp(c, 40));
        addView(dots, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        if (pin) {
            String[][] rows = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"},
                    {bio ? "بصمة" : "", "0", "⌫"}};
            for (String[] r : rows) {
                LinearLayout row = new LinearLayout(c);
                row.setOrientation(HORIZONTAL);
                for (String k : r) {
                    LayoutParams kp = new LayoutParams(Ui.dp(c, 68), Ui.dp(c, 54));
                    int g = Ui.dp(c, 4);
                    kp.setMargins(g, g, g, g);
                    row.addView(key(k), kp);
                }
                addView(row);
            }
        } else if (bio) {
            addView(key("بصمة"), new LayoutParams(Ui.dp(c, 200), Ui.dp(c, 58)));
        }
        TextView close = key("إلغاء");
        close.setTextSize(15);
        LayoutParams cp = new LayoutParams(Ui.dp(c, 200), Ui.dp(c, 48));
        cp.topMargin = Ui.dp(c, 6);
        addView(close, cp);
        handler.postDelayed(idle, IDLE_MS);
    }

    private TextView key(final String k) {
        Context c = getContext();
        TextView t = Ui.text(c, k, k.length() == 1 ? 24 : 16, Ui.TEXT, false);
        t.setGravity(Gravity.CENTER);
        if (k.isEmpty()) {
            return t;
        }
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setBackground(Ui.round(c, 0x22FFFFFF, 16));
        t.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                press(k);
            }
        });
        int g = Ui.dp(c, 4);
        t.setPadding(g, g, g, g);
        return t;
    }

    private void press(String k) {
        handler.removeCallbacks(idle);
        handler.postDelayed(idle, IDLE_MS);
        if ("إلغاء".equals(k)) {
            listener.onClose();
            return;
        }
        if ("بصمة".equals(k)) {
            listener.onFingerprint();
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (now < waitUntil) {
            dots.setText("استنى " + Strict.ar((int) ((waitUntil - now) / 1000L) + 1) + " ثانية");
            return;
        }
        if ("⌫".equals(k)) {
            if (typed.length() > 0) {
                typed.setLength(typed.length() - 1);
            }
        } else if (typed.length() < 8) {
            typed.append(k);
        }
        StringBuilder d = new StringBuilder();
        for (int i = 0; i < typed.length(); i++) {
            d.append("● ");
        }
        dots.setText(d.toString().trim());
        String code = Unlock.pinCode(getContext());
        if (typed.length() == code.length()) {
            if (typed.toString().equals(code)) {
                wrong = 0;
                listener.onOpen();
            } else {
                typed.setLength(0);
                wrong++;
                if (wrong >= MAX_WRONG) {
                    wrong = 0;
                    waitUntil = now + WAIT_MS;
                    dots.setText("غلط كتير، استنى ٣٠ ثانية");
                } else {
                    dots.setText("غلط، جرب تاني");
                }
            }
        }
    }

    void release() {
        handler.removeCallbacks(idle);
    }
}
