package com.mahmoud.touchlock;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Setup page: pick the rectangle that will be blocked. */
public class AreaActivity extends Activity {

    public static final String EXTRA_SHOT = "shot";
    public static final String EXTRA_BLACK = "black";

    private AreaView areaView;

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, 0);
        String path = getIntent().getStringExtra(EXTRA_SHOT);
        boolean black = getIntent().getBooleanExtra(EXTRA_BLACK, false);
        Bitmap bmp = null;
        if (path != null) {
            bmp = BitmapFactory.decodeFile(path);
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0B1220);
        root.setPadding(dp(14), dp(34), dp(14), dp(14));
        TextView title = new TextView(this);
        title.setText("حدد المنطقة اللي تتقفل");
        title.setTextColor(Color.WHITE);
        title.setTextSize(20);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title);
        TextView sub = new TextView(this);
        String note = bmp != null ? "اسحب المربع أو مقابضه. اللمس هيتمنع جوه المربع بس."
                : black ? "التطبيق ده بيمنع التصوير (الصورة طلعت سودا). استخدم الإطار بدلها."
                : "مقدرتش أصور الشاشة. استخدم الإطار بدلها.";
        sub.setText(note);
        sub.setTextColor(0xFF9FB0CC);
        sub.setTextSize(13);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(4), 0, dp(8));
        root.addView(sub);

        areaView = new AreaView(bmp);
        root.addView(areaView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(10), 0, 0);
        row.addView(btn("إلغاء", 0xFF2A3550, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        }), new LinearLayout.LayoutParams(0, dp(52), 1f));
        row.addView(btn("الشاشة كلها", 0xFF2A3550, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                areaView.reset();
            }
        }), lpMargin());
        row.addView(btn("تأكيد وابدأ", 0xFF2563FF, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirm();
            }
        }), new LinearLayout.LayoutParams(0, dp(52), 1.4f));
        root.addView(row);
        setContentView(root);
    }

    private LinearLayout.LayoutParams lpMargin() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(52), 1.2f);
        p.leftMargin = dp(8);
        p.rightMargin = dp(8);
        return p;
    }

    private Button btn(String text, int color, View.OnClickListener l) {
        Button x = new Button(this);
        x.setText(text);
        x.setTextColor(Color.WHITE);
        x.setTextSize(16);
        x.setAllCaps(false);
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(14));
        x.setBackground(g);
        x.setOnClickListener(l);
        return x;
    }

    private void confirm() {
        float[] r = areaView.rect();
        Prefs.setI(this, "aL", Math.round(r[0] * 10000));
        Prefs.setI(this, "aT", Math.round(r[1] * 10000));
        Prefs.setI(this, "aR", Math.round(r[2] * 10000));
        Prefs.setI(this, "aB", Math.round(r[3] * 10000));
        startService(new Intent(this, LockService.class).setAction(LockService.ACTION_LOCK)
                .putExtra(LockService.EXTRA_PARTIAL, true));
        finish();
    }

    /** Draws the screenshot (or a phone frame with a grid) and the movable, resizable box. */
    private class AreaView extends View {
        private final Bitmap bmp;
        private final float[] r = {0f, 0f, 1f, 1f};
        private final RectF prev = new RectF();
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float realW, realH;
        private int mode; // 0 none, 1 move, 2 resize
        private boolean eL, eT, eR, eB;
        private float lastX, lastY;

        AreaView(Bitmap bmp) {
            super(AreaActivity.this);
            this.bmp = bmp;
            DisplayMetrics dm = getResources().getDisplayMetrics();
            float a = dm.widthPixels, c = dm.heightPixels;
            boolean land = bmp != null ? bmp.getWidth() > bmp.getHeight() : a > c;
            realW = land ? Math.max(a, c) : Math.min(a, c);
            realH = land ? Math.min(a, c) : Math.max(a, c);
            // restore a saved box
            if (Prefs.i(AreaActivity.this, "aR", 10000) > 0) {
                r[0] = Prefs.i(AreaActivity.this, "aL", 0) / 10000f;
                r[1] = Prefs.i(AreaActivity.this, "aT", 0) / 10000f;
                r[2] = Prefs.i(AreaActivity.this, "aR", 10000) / 10000f;
                r[3] = Prefs.i(AreaActivity.this, "aB", 10000) / 10000f;
            }
        }

        float[] rect() {
            return r.clone();
        }

        void reset() {
            r[0] = 0;
            r[1] = 0;
            r[2] = 1;
            r[3] = 1;
            invalidate();
        }

        private float minW() {
            return Math.min(1f, 96f * getResources().getDisplayMetrics().density / realW);
        }

        private float minH() {
            return Math.min(1f, 96f * getResources().getDisplayMetrics().density / realH);
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            float aspect = realW / realH;
            float pad = dp(10);
            float aw = w - 2 * pad, ah = h - 2 * pad;
            float pw, ph;
            if (aw / ah > aspect) {
                ph = ah;
                pw = ah * aspect;
            } else {
                pw = aw;
                ph = aw / aspect;
            }
            prev.set((w - pw) / 2f, (h - ph) / 2f, (w + pw) / 2f, (h + ph) / 2f);
        }

        private RectF sel() {
            return new RectF(prev.left + r[0] * prev.width(), prev.top + r[1] * prev.height(),
                    prev.left + r[2] * prev.width(), prev.top + r[3] * prev.height());
        }

        @Override
        protected void onDraw(Canvas c) {
            p.setStyle(Paint.Style.FILL);
            if (bmp != null) {
                c.drawBitmap(bmp, null, prev, p);
            } else {
                p.setColor(0xFF1B2438);
                c.drawRoundRect(prev, dp(18), dp(18), p);
                p.setColor(0x33FFFFFF);
                p.setStrokeWidth(dp(1));
                for (int i = 1; i < 8; i++) {
                    float x = prev.left + prev.width() * i / 8f;
                    c.drawLine(x, prev.top, x, prev.bottom, p);
                }
                for (int i = 1; i < 16; i++) {
                    float y = prev.top + prev.height() * i / 16f;
                    c.drawLine(prev.left, y, prev.right, y, p);
                }
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(3));
                p.setColor(0xFF6B7A99);
                c.drawRoundRect(prev, dp(18), dp(18), p);
                p.setStyle(Paint.Style.FILL);
            }
            RectF s = sel();
            // dim outside
            p.setColor(0x99000000);
            c.drawRect(prev.left, prev.top, prev.right, s.top, p);
            c.drawRect(prev.left, s.bottom, prev.right, prev.bottom, p);
            c.drawRect(prev.left, s.top, s.left, s.bottom, p);
            c.drawRect(s.right, s.top, prev.right, s.bottom, p);
            p.setColor(0x223B82F6);
            c.drawRect(s, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(3));
            p.setColor(0xFF3B82F6);
            c.drawRect(s, p);
            p.setStyle(Paint.Style.FILL);
            float[][] hs = handles(s);
            for (float[] h : hs) {
                p.setColor(Color.WHITE);
                c.drawCircle(h[0], h[1], dp(9), p);
                p.setColor(0xFF3B82F6);
                c.drawCircle(h[0], h[1], dp(5), p);
            }
            p.setColor(Color.WHITE);
            p.setTextSize(dp(12));
            p.setTextAlign(Paint.Align.CENTER);
            String label = Math.round((r[2] - r[0]) * realW / getResources().getDisplayMetrics().density)
                    + " x " + Math.round((r[3] - r[1]) * realH / getResources().getDisplayMetrics().density) + " dp";
            c.drawText(label, s.centerX(), s.centerY() + dp(4), p);
        }

        private float[][] handles(RectF s) {
            return new float[][]{
                    {s.left, s.top}, {s.centerX(), s.top}, {s.right, s.top},
                    {s.left, s.centerY()}, {s.right, s.centerY()},
                    {s.left, s.bottom}, {s.centerX(), s.bottom}, {s.right, s.bottom}};
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX(), y = e.getY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    RectF s = sel();
                    float slop = dp(30);
                    mode = 0;
                    eL = eT = eR = eB = false;
                    float best = slop;
                    int bi = -1;
                    float[][] hs = handles(s);
                    for (int i = 0; i < hs.length; i++) {
                        float d = (float) Math.hypot(x - hs[i][0], y - hs[i][1]);
                        if (d < best) {
                            best = d;
                            bi = i;
                        }
                    }
                    if (bi >= 0) {
                        mode = 2;
                        eL = bi == 0 || bi == 3 || bi == 5;
                        eR = bi == 2 || bi == 4 || bi == 7;
                        eT = bi == 0 || bi == 1 || bi == 2;
                        eB = bi == 5 || bi == 6 || bi == 7;
                    } else if (s.contains(x, y)) {
                        mode = 1;
                    }
                    lastX = x;
                    lastY = y;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                }
                case MotionEvent.ACTION_MOVE: {
                    float dx = (x - lastX) / prev.width();
                    float dy = (y - lastY) / prev.height();
                    lastX = x;
                    lastY = y;
                    if (mode == 1) {
                        float w = r[2] - r[0], h = r[3] - r[1];
                        float nl = Math.max(0f, Math.min(1f - w, r[0] + dx));
                        float nt = Math.max(0f, Math.min(1f - h, r[1] + dy));
                        r[0] = nl;
                        r[1] = nt;
                        r[2] = nl + w;
                        r[3] = nt + h;
                    } else if (mode == 2) {
                        if (eL) {
                            r[0] = Math.max(0f, Math.min(r[2] - minW(), r[0] + dx));
                        }
                        if (eR) {
                            r[2] = Math.min(1f, Math.max(r[0] + minW(), r[2] + dx));
                        }
                        if (eT) {
                            r[1] = Math.max(0f, Math.min(r[3] - minH(), r[1] + dy));
                        }
                        if (eB) {
                            r[3] = Math.min(1f, Math.max(r[1] + minH(), r[3] + dy));
                        }
                    }
                    invalidate();
                    return true;
                }
                default:
                    mode = 0;
                    return true;
            }
        }
    }
}
