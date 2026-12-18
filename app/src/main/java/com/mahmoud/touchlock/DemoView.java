package com.mahmoud.touchlock;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Small looping animation that shows what one setting does. */
public class DemoView extends View {

    private final String type;
    private float t;
    private ValueAnimator anim;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float d;

    private final float sc;
    private final int sizeDp;

    public DemoView(Context c, String type) {
        this(c, type, 84);
    }

    public DemoView(Context c, String type, int sizeDp) {
        super(c);
        this.type = type;
        this.sizeDp = sizeDp;
        this.sc = sizeDp / 84f;
        d = c.getResources().getDisplayMetrics().density;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
    }

    private float gw() {
        return getWidth() / sc;
    }

    private float gh() {
        return getHeight() / sc;
    }

    private float dp(float v) {
        return v * d;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(2800);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                t = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        anim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (anim != null) {
            anim.cancel();
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension((int) (sizeDp * d), (int) (sizeDp * d));
    }

    private float tri() {
        return t < 0.5f ? t * 2f : (1f - t) * 2f;
    }

    private float ramp(float v, float a, float b) {
        float x = (v - a) / (b - a);
        if (x < 0) {
            x = 0;
        }
        if (x > 1) {
            x = 1;
        }
        return x * x * (3 - 2 * x);
    }

    private int mix(int a, int b, float f) {
        int ar = Color.red(a), ag = Color.green(a), ab = Color.blue(a);
        int br = Color.red(b), bg = Color.green(b), bb = Color.blue(b);
        return Color.rgb((int) (ar + (br - ar) * f), (int) (ag + (bg - ag) * f), (int) (ab + (bb - ab) * f));
    }

    private float px;
    private float py;
    private float pw;
    private float ph;

    private void phone(Canvas c, int screen, float dx) {
        pw = dp(40);
        ph = dp(68);
        px = (gw() - pw) / 2f + dx;
        py = (gh() - ph) / 2f;
        r.set(px, py, px + pw, py + ph);
        p.setStyle(Paint.Style.FILL);
        p.setColor(screen);
        c.drawRoundRect(r, dp(7), dp(7), p);
        line.setColor(0xFFDDDDDD);
        line.setStrokeWidth(dp(2));
        c.drawRoundRect(r, dp(7), dp(7), line);
    }

    private void ring(Canvas c, float cx, float cy, float prog, int col) {
        line.setStrokeWidth(dp(3));
        line.setColor(0x55FFFFFF);
        r.set(cx - dp(11), cy - dp(11), cx + dp(11), cy + dp(11));
        c.drawArc(r, 0, 360, false, line);
        line.setColor(col);
        c.drawArc(r, -90, 360f * prog, false, line);
    }

    private void finger(Canvas c, float cx, float cy, boolean down) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(down ? 0xFFFFFFFF : 0x99FFFFFF);
        c.drawCircle(cx, cy, dp(down ? 4 : 3), p);
    }

    @Override
    protected void onDraw(Canvas c) {
        c.save();
        c.scale(sc, sc);
        drawDemo(c);
        c.restore();
    }

    private void drawDemo(Canvas c) {
        int blue = 0xFF3D7BD9;
        float w = gw();
        float h = gh();
        switch (type) {
            case "black": {
                float f = ramp(tri(), 0.25f, 0.6f);
                phone(c, mix(blue, Color.BLACK, f), 0);
                if (f > 0.9f) {
                    LockGlyph.draw(c, px + pw / 2, py + ph / 2, dp(16), 0xFFFFFFFF);
                }
                break;
            }
            case "lowBright": {
                float f = ramp(tri(), 0.2f, 0.7f);
                phone(c, mix(0xFFFFE082, 0xFF2E2A1A, f), 0);
                p.setStyle(Paint.Style.FILL);
                p.setColor(mix(0xFFFFC107, 0xFF5A5030, f));
                float sr = dp(7) - dp(3) * f;
                c.drawCircle(px + pw / 2, py + ph / 2, sr, p);
                line.setStrokeWidth(dp(2));
                line.setColor(mix(0xFFFFC107, 0x00FFC107, f));
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    float cx = px + pw / 2;
                    float cy = py + ph / 2;
                    c.drawLine(cx + (float) Math.cos(a) * dp(11), cy + (float) Math.sin(a) * dp(11),
                            cx + (float) Math.cos(a) * dp(15), cy + (float) Math.sin(a) * dp(15), line);
                }
                break;
            }
            case "keepOn": {
                phone(c, 0xFFFFF3C4, 0);
                float cx = px + pw / 2;
                float cy = py + ph / 2;
                line.setStrokeWidth(dp(2));
                line.setColor(0xFF444444);
                c.drawCircle(cx, cy, dp(12), line);
                double a = t * Math.PI * 2 - Math.PI / 2;
                c.drawLine(cx, cy, cx + (float) Math.cos(a) * dp(9), cy + (float) Math.sin(a) * dp(9), line);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF2E7D32);
                c.drawCircle(px + pw - dp(8), py + dp(8), dp(3), p);
                break;
            }
            case "indicator": {
                phone(c, blue, 0);
                float f = ramp(tri(), 0.1f, 0.4f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xCC000000);
                float top = py + dp(6) - (1 - f) * dp(20);
                r.set(px + dp(5), top, px + pw - dp(5), top + dp(11));
                c.drawRoundRect(r, dp(3), dp(3), p);
                LockGlyph.draw(c, px + pw / 2, top + dp(5.5f), dp(8), 0xFFFFFFFF);
                break;
            }
            case "hint": {
                phone(c, blue, 0);
                float f = ramp(tri(), 0.15f, 0.45f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (170 * f), 0, 0, 0));
                r.set(px + dp(5), py + ph - dp(18), px + pw - dp(5), py + ph - dp(8));
                c.drawRoundRect(r, dp(3), dp(3), p);
                p.setColor(Color.argb((int) (255 * f), 255, 255, 255));
                c.drawRect(px + dp(9), py + ph - dp(14), px + pw - dp(9), py + ph - dp(12), p);
                break;
            }
            case "vibrate": {
                float on = t < 0.5f ? 1f : 0f;
                float dx = on * (float) Math.sin(t * 90) * dp(2.5f);
                phone(c, blue, dx);
                LockGlyph.draw(c, px + pw / 2, py + ph / 2, dp(16), 0xFFFFFFFF);
                if (on > 0) {
                    line.setStrokeWidth(dp(2));
                    line.setColor(0xFFFFFFFF);
                    r.set(px - dp(12), py + ph / 2 - dp(10), px - dp(4), py + ph / 2 + dp(10));
                    c.drawArc(r, 120, 120, false, line);
                    r.set(px + pw + dp(4), py + ph / 2 - dp(10), px + pw + dp(12), py + ph / 2 + dp(10));
                    c.drawArc(r, -60, 120, false, line);
                }
                break;
            }
            case "corner": {
                float prog = ramp(t, 0.1f, 0.75f);
                phone(c, 0xFF1B1B1B, 0);
                LockGlyph.draw(c, px + pw / 2, py + ph / 2, dp(16), 0x66FFFFFF);
                float cx = px + pw - dp(12);
                float cy = py + dp(14);
                ring(c, cx, cy, prog, 0xFF4CAF50);
                finger(c, cx, cy, t > 0.05f && t < 0.85f);
                if (t > 0.78f) {
                    LockGlyph.draw(c, px + pw / 2, py + ph / 2, dp(16), 0xFF4CAF50);
                }
                break;
            }
            case "twoFinger": {
                float prog = ramp(t, 0.1f, 0.75f);
                phone(c, 0xFF1B1B1B, 0);
                float cy = py + ph / 2;
                ring(c, px + pw / 2 - dp(9), cy, prog, 0xFF4CAF50);
                ring(c, px + pw / 2 + dp(9), cy + dp(6), prog, 0xFF4CAF50);
                finger(c, px + pw / 2 - dp(9), cy, t > 0.05f && t < 0.85f);
                finger(c, px + pw / 2 + dp(9), cy + dp(6), t > 0.05f && t < 0.85f);
                break;
            }
            case "blockKeys": {
                phone(c, blue, 0);
                float by = py + ph - dp(9);
                line.setStrokeWidth(dp(2));
                line.setColor(0xFFFFFFFF);
                float x1 = px + pw * 0.22f;
                float x2 = px + pw * 0.5f;
                float x3 = px + pw * 0.78f;
                c.drawLine(x1 - dp(3), by, x1 + dp(3), by - dp(3), line);
                c.drawLine(x1 - dp(3), by, x1 + dp(3), by + dp(3), line);
                c.drawCircle(x2, by, dp(3), line);
                c.drawRect(x3 - dp(3), by - dp(3), x3 + dp(3), by + dp(3), line);
                float f = ramp(tri(), 0.2f, 0.5f);
                if (f > 0) {
                    line.setColor(Color.argb((int) (255 * f), 255, 82, 82));
                    line.setStrokeWidth(dp(3));
                    c.drawLine(px + dp(4), by - dp(7), px + pw - dp(4), by + dp(7), line);
                    c.drawLine(px + dp(4), by + dp(7), px + pw - dp(4), by - dp(7), line);
                }
                break;
            }
            case "auto": {
                phone(c, 0xFF1B1B1B, 0);
                float cx = px + pw / 2;
                float cy = py + ph / 2;
                boolean done = t > 0.8f;
                if (!done) {
                    line.setStrokeWidth(dp(2));
                    line.setColor(0xFFFFFFFF);
                    c.drawCircle(cx, cy, dp(13), line);
                    double a = (t / 0.8f) * Math.PI * 2 - Math.PI / 2;
                    c.drawLine(cx, cy, cx + (float) Math.cos(a) * dp(10), cy + (float) Math.sin(a) * dp(10), line);
                } else {
                    line.setStrokeWidth(dp(4));
                    line.setColor(0xFF4CAF50);
                    c.drawLine(cx - dp(8), cy, cx - dp(2), cy + dp(6), line);
                    c.drawLine(cx - dp(2), cy + dp(6), cx + dp(9), cy - dp(6), line);
                }
                break;
            }
            case "volume": {
                phone(c, 0xFF1B1B1B, 0);
                float up = t > 0.15f && t < 0.7f ? 1f : 0f;
                p.setStyle(Paint.Style.FILL);
                p.setColor(up > 0 ? 0xFF4CAF50 : 0xFF888888);
                r.set(px + pw, py + dp(14), px + pw + dp(4), py + dp(26));
                c.drawRoundRect(r, dp(2), dp(2), p);
                r.set(px + pw, py + dp(30), px + pw + dp(4), py + dp(42));
                c.drawRoundRect(r, dp(2), dp(2), p);
                LockGlyph.draw(c, px + pw / 2, py + ph / 2, dp(16), up > 0 ? 0xFF4CAF50 : 0x55FFFFFF);
                break;
            }
            case "bubble": {
                phone(c, blue, 0);
                float f = ramp(tri(), 0.15f, 0.55f);
                float ph2 = dp(16);
                float py2 = py + ph / 2 - dp(12);
                float pillX = px + pw - dp(6);
                p.setStyle(Paint.Style.FILL);
                float dw = dp(30) * f;
                if (f > 0) {
                    p.setColor(0xDD1E1E1E);
                    r.set(pillX - dw - dp(2), py2 - dp(2), pillX - dp(2), py2 + dp(18));
                    c.drawRoundRect(r, dp(5), dp(5), p);
                    if (f > 0.8f) {
                        p.setColor(0xFF000000);
                        r.set(pillX - dp(27), py2 + dp(1), pillX - dp(16), py2 + dp(15));
                        c.drawRoundRect(r, dp(3), dp(3), p);
                        p.setColor(0x66FFFFFF);
                        r.set(pillX - dp(14), py2 + dp(1), pillX - dp(5), py2 + dp(15));
                        c.drawRoundRect(r, dp(3), dp(3), p);
                    }
                }
                p.setColor(0xFF1E1E1E);
                r.set(pillX, py2 - dp(2), pillX + dp(10), py2 + dp(18));
                c.drawRoundRect(r, dp(4), dp(4), p);
                LockGlyph.draw(c, pillX + dp(4), py2 + dp(8), dp(7), 0xFFFFFFFF);
                break;
            }
            case "alpha": {
                phone(c, blue, 0);
                float f = 0.25f + 0.75f * (1f - tri());
                float py2 = py + ph / 2 - dp(14);
                float pillX = px + pw - dp(6);
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb((int) (230 * f), 30, 30, 30));
                r.set(pillX, py2, pillX + dp(10), py2 + dp(28));
                c.drawRoundRect(r, dp(4), dp(4), p);
                LockGlyph.draw(c, pillX + dp(4), py2 + dp(14), dp(8), Color.argb((int) (255 * f), 255, 255, 255));
                break;
            }
            case "pin": {
                phone(c, 0xFF1B1B1B, 0);
                p.setStyle(Paint.Style.FILL);
                int lit = (int) (t * 5f);
                for (int row = 0; row < 3; row++) {
                    for (int col = 0; col < 3; col++) {
                        int k = row * 3 + col;
                        p.setColor(k == lit + 2 ? 0xFF4CAF50 : 0x66FFFFFF);
                        c.drawCircle(px + pw * (0.28f + 0.22f * col), py + ph * (0.32f + 0.17f * row), dp(3), p);
                    }
                }
                break;
            }
            case "bio": {
                phone(c, 0xFF1B1B1B, 0);
                Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
                ring.setStyle(Paint.Style.STROKE);
                ring.setStrokeWidth(dp(1.5f));
                ring.setColor(t > 0.5f ? 0xFF4CAF50 : 0xAAFFFFFF);
                float cx = px + pw / 2;
                float cy = py + ph / 2;
                for (int i = 1; i <= 3; i++) {
                    c.drawCircle(cx, cy, dp(3) * i, ring);
                }
                break;
            }
            case "taps": {
                phone(c, blue, 0);
                int n = (int) (t * 6f);
                finger(c, px + dp(8), py + ph - dp(8), n % 2 == 0 && n < 5);
                break;
            }
            default:
                phone(c, blue, 0);
                break;
        }
    }
}
