package dev.mahmoud.touchbridge;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Dead-Zone Mapper: draws a grid over the whole screen and records which cells never got a touch.
 * Whatever is left untouched is the part of the glass that does not respond.
 */
public class MapperActivity extends Activity {

    private static final int COLS = 6;
    private static final int ROWS = 10;

    private Grid grid;
    private TextView status;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0B1220);

        TextView head = new TextView(this);
        head.setText("فاحص المنطقة الميتة\nمرر صباعك على الشاشة كلها ببطء. الخلية اللي مسجلتش لمسة هي الميتة.");
        head.setTextColor(0xFFE8EEF9);
        head.setTextSize(13);
        head.setGravity(Gravity.CENTER);
        head.setPadding(dp(12), dp(12), dp(12), dp(8));
        root.addView(head, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        grid = new Grid(this);
        root.addView(grid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        status = new TextView(this);
        status.setTextColor(0xFF9FE3B0);
        status.setTextSize(12);
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(8), dp(6), dp(8), dp(2));
        root.addView(status, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(dp(8), dp(6), dp(8), dp(12));
        bar.addView(btn("إعادة", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                grid.reset();
                status.setText("");
            }
        }));
        bar.addView(btn("خلصت", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finishTest();
            }
        }));
        root.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        grid.post(new Runnable() {
            @Override
            public void run() {
                grid.reset();
            }
        });
    }

    private void finishTest() {
        List<Integer> dead = grid.deadCells();
        String raw = DeadZones.join(COLS, ROWS, dead);
        Prefs.setS(this, "deadzones", raw);
        if (dead.isEmpty()) {
            status.setText("كل الشاشة سجلت لمس. مفيش منطقة ميتة.");
            Toast.makeText(this, "كل الشاشة شغالة", Toast.LENGTH_LONG).show();
            return;
        }
        float[] bb = DeadZones.boundingBox(COLS, ROWS, dead);
        if (bb != null) {
            Regions.upsert(this, "من الفاحص", bb[0], bb[1], bb[2], bb[3]);
        }
        status.setText("الخلايا الميتة: " + dead.size() + " من " + (COLS * ROWS)
                + "\nاتعملت منطقة اسمها «من الفاحص» تقدر تفتحها من اللوحة");
        Toast.makeText(this, "اتعملت منطقة «من الفاحص»", Toast.LENGTH_LONG).show();
    }

    private TextView btn(String text, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(14);
        t.setTextColor(0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(12), 0, dp(12));
        t.setOnClickListener(l);
        t.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return t;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /** The grid itself: green means the cell felt a touch, dark red means it never did. */
    private class Grid extends View {
        private final boolean[] hit = new boolean[COLS * ROWS];
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();

        Grid(Context c) {
            super(c);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(1.5f);
            line.setColor(0x55FFFFFF);
            text.setTextAlign(Paint.Align.CENTER);
            text.setTextSize(dp(10));
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        void reset() {
            for (int i = 0; i < hit.length; i++) {
                hit[i] = false;
            }
            invalidate();
        }

        List<Integer> deadCells() {
            List<Integer> out = new ArrayList<Integer>();
            for (int i = 0; i < hit.length; i++) {
                if (!hit[i]) {
                    out.add(i);
                }
            }
            return out;
        }

        private void mark(float x, float y) {
            int cw = Math.max(1, getWidth() / COLS);
            int ch = Math.max(1, getHeight() / ROWS);
            int c = (int) (x / cw);
            int r = (int) (y / ch);
            if (c < 0 || c >= COLS || r < 0 || r >= ROWS) {
                return;
            }
            int i = r * COLS + c;
            if (!hit[i]) {
                hit[i] = true;
                invalidate();
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_MOVE:
                case MotionEvent.ACTION_UP:
                    for (int i = 0; i < e.getPointerCount(); i++) {
                        mark(e.getX(i), e.getY(i));
                    }
                    return true;
            }
            return true;
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            float cw = w / (float) COLS;
            float ch = h / (float) ROWS;
            for (int r = 0; r < ROWS; r++) {
                for (int col = 0; col < COLS; col++) {
                    boolean ok = hit[r * COLS + col];
                    fill.setColor(ok ? 0x5534D399 : 0x22FF5C5C);
                    box.set(col * cw, r * ch, (col + 1) * cw, (r + 1) * ch);
                    c.drawRect(box, fill);
                    c.drawRect(box, line);
                    text.setColor(ok ? 0xCCFFFFFF : 0x88FF9A9A);
                    c.drawText(ok ? "✓" : "؟",
                            box.centerX(), box.centerY() + dp(4), text);
                }
            }
        }
    }
}
