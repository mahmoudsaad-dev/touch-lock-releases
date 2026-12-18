package com.mahmoud.touchlock;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

/** Vector padlock: body + shackle. size is the overall height in px. */
public final class LockGlyph {
    private static final Paint FILL = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint LINE = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF R = new RectF();

    static {
        LINE.setStyle(Paint.Style.STROKE);
    }

    private LockGlyph() {
    }

    public static void draw(Canvas c, float cx, float cy, float size, int color) {
        FILL.setColor(color);
        LINE.setColor(color);
        LINE.setStrokeWidth(Math.max(1.5f, size * 0.12f));
        float bodyW = size * 0.78f;
        float bodyH = size * 0.50f;
        float top = cy - size / 2f + size * 0.50f;
        R.set(cx - bodyW / 2f, top, cx + bodyW / 2f, top + bodyH);
        c.drawRoundRect(R, size * 0.10f, size * 0.10f, FILL);
        float sw = bodyW * 0.62f;
        float sTop = cy - size / 2f;
        R.set(cx - sw / 2f, sTop, cx + sw / 2f, sTop + sw);
        c.drawArc(R, 180, 180, false, LINE);
        c.drawLine(cx - sw / 2f, sTop + sw / 2f, cx - sw / 2f, top, LINE);
        c.drawLine(cx + sw / 2f, sTop + sw / 2f, cx + sw / 2f, top, LINE);
    }
}
