package dev.mahmoud.touchbridge;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

/**
 * The glyph on the floating button: a small screen with the side strip filled in.
 * Same weight and style as the lock glyph in the other app, so the two buttons match.
 */
public final class MirrorGlyph {
    private static final Paint FILL = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint LINE = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF R = new RectF();
    private static final RectF R2 = new RectF();

    static {
        LINE.setStyle(Paint.Style.STROKE);
    }

    private MirrorGlyph() {
    }

    public static void draw(Canvas c, float cx, float cy, float size, int color) {
        FILL.setColor(color);
        LINE.setColor(color);
        LINE.setStrokeWidth(Math.max(1.5f, size * 0.10f));
        float w = size * 0.88f;
        float h = size * 0.74f;
        R.set(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f);
        c.drawRoundRect(R, size * 0.13f, size * 0.13f, LINE);
        float barW = w * 0.24f;
        R2.set(cx + w / 2f - barW - size * 0.07f, cy - h / 2f + size * 0.12f,
                cx + w / 2f - size * 0.07f, cy + h / 2f - size * 0.12f);
        c.drawRoundRect(R2, size * 0.06f, size * 0.06f, FILL);
    }
}
