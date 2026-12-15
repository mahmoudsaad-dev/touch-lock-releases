package dev.mahmoud.touchbridge;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Marks one broken region: drag it, drag its corners, name it. */
public class RegionActivity extends Activity {

    private RectView rectView;
    private EditText nameInput;
    private String editing;

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        editing = getIntent().getStringExtra("name");

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xF70B1220);

        rectView = new RectView();
        root.addView(rectView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(dp(14), dp(34), dp(14), dp(10));

        TextView title = new TextView(this);
        title.setText("حدد المنطقة المكسورة");
        title.setTextColor(Color.WHITE);
        title.setTextSize(19);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        top.addView(title);

        TextView sub = new TextView(this);
        sub.setText("اسحب المستطيل أو أركانه. أي حتة جواه بتبقى في اللوحة.");
        sub.setTextColor(0xFF9FB0CC);
        sub.setTextSize(12);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(4), 0, dp(8));
        top.addView(sub);

        nameInput = new EditText(this);
        nameInput.setHint("اسم المنطقة");
        nameInput.setText(editing != null ? editing : nextName());
        nameInput.setTextColor(Color.WHITE);
        nameInput.setHintTextColor(0xFF6F7F99);
        nameInput.setTextSize(14);
        nameInput.setSingleLine(true);
        GradientDrawable nb = new GradientDrawable();
        nb.setColor(0xFF141C2B);
        nb.setCornerRadius(dp(12));
        nameInput.setBackground(nb);
        nameInput.setPadding(dp(12), dp(8), dp(12), dp(8));
        top.addView(nameInput, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(46)));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(8), 0, 0);
        row.addView(btn("إلغاء", 0xFF2A3550, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        }), new LinearLayout.LayoutParams(0, dp(48), 1f));
        row.addView(btn("حفظ", 0xFF2563FF, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                save();
            }
        }), lp());
        top.addView(row);

        root.addView(top, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP));

        setContentView(root);
    }

    private String nextName() {
        return "منطقة " + (Regions.load(this).size() + 1);
    }

    private LinearLayout.LayoutParams lp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(48), 1.4f);
        p.leftMargin = dp(8);
        return p;
    }

    private TextView btn(String text, int color, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(Color.WHITE);
        t.setTextSize(15);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(12));
        t.setBackground(g);
        t.setOnClickListener(l);
        return t;
    }

    private void save() {
        String name = nameInput.getText().toString().trim();
        if (name.isEmpty()) {
            Toast.makeText(this, "اكتب اسم للمنطقة", Toast.LENGTH_SHORT).show();
            return;
        }
        float[] r = rectView.rect();
        if (editing != null && !editing.equals(name)) {
            Regions.remove(this, editing);
        }
        Regions.upsert(this, name, r[0], r[1], r[2], r[3]);
        int idx = -1;
        java.util.List<Regions.R> list = Regions.load(this);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).name.equals(name)) {
                idx = i;
            }
        }
        if (idx >= 0) {
            Prefs.setI(this, "selRegion", idx);
        }
        setResult(RESULT_OK);
        finish();
    }

    private class RectView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] r = {0f, 0.75f, 1f, 1f};
        private int mode; // 0 none, 1 move, 2..5 corners
        private float lastX, lastY;

        RectView() {
            super(RegionActivity.this);
            if (editing != null) {
                java.util.List<Regions.R> list = Regions.load(RegionActivity.this);
                for (Regions.R x : list) {
                    if (x.name.equals(editing)) {
                        r[0] = x.l;
                        r[1] = x.t;
                        r[2] = x.r;
                        r[3] = x.b;
                    }
                }
            }
        }

        float[] rect() {
            return new float[]{r[0], r[1], r[2], r[3]};
        }

        private float handle() {
            return dp(26);
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x99000000);
            c.drawRect(0, 0, w, h, p);

            RectF box = new RectF(r[0] * w, r[1] * h, r[2] * w, r[3] * h);
            p.setColor(0x33FF6B6B);
            c.drawRect(box, p);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setColor(0xFFFF6B6B);
            c.drawRect(box, p);

            p.setStyle(Paint.Style.FILL);
            float hs = handle();
            float[] cx = {box.left, box.right, box.left, box.right};
            float[] cy = {box.top, box.top, box.bottom, box.bottom};
            for (int i = 0; i < 4; i++) {
                c.drawCircle(cx[i], cy[i], hs / 2f, p);
            }

            t.setColor(0xFFFFFFFF);
            t.setTextSize(dp(13));
            t.setTextAlign(Paint.Align.CENTER);
            c.drawText(Math.round((r[2] - r[0]) * 100) + "% × "
                            + Math.round((r[3] - r[1]) * 100) + "%",
                    box.centerX(), box.centerY(), t);
        }

        private void clampRect() {
            r[0] = Math.max(0f, Math.min(r[0], 0.96f));
            r[1] = Math.max(0f, Math.min(r[1], 0.96f));
            r[2] = Math.max(r[0] + 0.04f, Math.min(r[2], 1f));
            r[3] = Math.max(r[1] + 0.04f, Math.min(r[3], 1f));
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX();
            float y = e.getY();
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                return true;
            }
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    float[] cx = {r[0] * w, r[2] * w, r[0] * w, r[2] * w};
                    float[] cy = {r[1] * h, r[1] * h, r[3] * h, r[3] * h};
                    mode = 0;
                    for (int i = 0; i < 4; i++) {
                        if (Math.hypot(x - cx[i], y - cy[i]) <= handle()) {
                            mode = 2 + i;
                        }
                    }
                    if (mode == 0 && x > r[0] * w && x < r[2] * w && y > r[1] * h && y < r[3] * h) {
                        mode = 1;
                    }
                    lastX = x;
                    lastY = y;
                    return true;
                }
                case MotionEvent.ACTION_MOVE: {
                    float dx = (x - lastX) / w;
                    float dy = (y - lastY) / h;
                    if (mode == 1) {
                        r[0] += dx;
                        r[2] += dx;
                        r[1] += dy;
                        r[3] += dy;
                        if (r[0] < 0) {
                            r[2] -= r[0];
                            r[0] = 0;
                        }
                        if (r[2] > 1) {
                            r[0] -= (r[2] - 1);
                            r[2] = 1;
                        }
                        if (r[1] < 0) {
                            r[3] -= r[1];
                            r[1] = 0;
                        }
                        if (r[3] > 1) {
                            r[1] -= (r[3] - 1);
                            r[3] = 1;
                        }
                    } else if (mode == 2) {
                        r[0] += dx;
                        r[1] += dy;
                    } else if (mode == 3) {
                        r[2] += dx;
                        r[1] += dy;
                    } else if (mode == 4) {
                        r[0] += dx;
                        r[3] += dy;
                    } else if (mode == 5) {
                        r[2] += dx;
                        r[3] += dy;
                    }
                    clampRect();
                    lastX = x;
                    lastY = y;
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    mode = 0;
                    return true;
            }
            return true;
        }
    }
}
