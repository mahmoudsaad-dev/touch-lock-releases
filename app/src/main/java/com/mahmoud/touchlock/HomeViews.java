package com.mahmoud.touchlock;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Custom-drawn views for the home page. */
public final class HomeViews {

    private HomeViews() {
    }

    /** Base: looping 0..1 animator, started while attached. */
    public abstract static class Looper extends View {
        protected float t;
        protected final float d;
        private ValueAnimator anim;
        private final long dur;

        Looper(Context c, long dur) {
            super(c);
            this.dur = dur;
            d = c.getResources().getDisplayMetrics().density;
        }

        protected float dp(float v) {
            return v * d;
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (dur <= 0) {
                return;
            }
            anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(dur);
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
    }

    static void shield(Canvas c, float cx, float cy, float w, float h, int fill, int stroke, float sw) {
        Path p = new Path();
        p.moveTo(cx, cy - h / 2f);
        p.cubicTo(cx + w * 0.25f, cy - h * 0.40f, cx + w * 0.42f, cy - h * 0.40f, cx + w / 2f, cy - h * 0.36f);
        p.lineTo(cx + w / 2f, cy + h * 0.04f);
        p.quadTo(cx + w / 2f, cy + h * 0.34f, cx, cy + h / 2f);
        p.quadTo(cx - w / 2f, cy + h * 0.34f, cx - w / 2f, cy + h * 0.04f);
        p.lineTo(cx - w / 2f, cy - h * 0.36f);
        p.cubicTo(cx - w * 0.42f, cy - h * 0.40f, cx - w * 0.25f, cy - h * 0.40f, cx, cy - h / 2f);
        p.close();
        Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
        f.setColor(fill);
        c.drawPath(p, f);
        Paint s = new Paint(Paint.ANTI_ALIAS_FLAG);
        s.setStyle(Paint.Style.STROKE);
        s.setStrokeWidth(sw);
        s.setStrokeJoin(Paint.Join.ROUND);
        s.setColor(stroke);
        c.drawPath(p, s);
    }

    /** Header logo: blue outlined shield with a lock. */
    public static class Logo extends Looper {
        public Logo(Context c) {
            super(c, 0);
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension((int) dp(44), (int) dp(50));
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth();
            float h = getHeight();
            shield(c, w / 2f, h / 2f, dp(38), dp(46), 0x222B7BFF, 0xFF2F8CFF, dp(3));
            LockGlyph.draw(c, w / 2f, h / 2f + dp(1), dp(20), 0xFF4DA3FF);
        }
    }

    /** Gear (settings) icon. */
    public static class Gear extends Looper {
        public Gear(Context c) {
            super(c, 0);
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension((int) dp(40), (int) dp(40));
        }

        @Override
        protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.STROKE);
            p.setColor(0xFFB8C4DA);
            p.setStrokeWidth(dp(2.5f));
            p.setStrokeCap(Paint.Cap.ROUND);
            c.drawCircle(cx, cy, dp(7), p);
            c.drawCircle(cx, cy, dp(3), p);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                c.drawLine(cx + (float) Math.cos(a) * dp(10), cy + (float) Math.sin(a) * dp(10),
                        cx + (float) Math.cos(a) * dp(13), cy + (float) Math.sin(a) * dp(13), p);
            }
        }
    }

    /** Small static icon: lock, moon, monitor, chevron. */
    public static class Icon extends Looper {
        private final String kind;
        private final int color;
        private final int sizeDp;

        public Icon(Context c, String kind, int color, int sizeDp) {
            super(c, 0);
            this.kind = kind;
            this.color = color;
            this.sizeDp = sizeDp;
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension((int) dp(sizeDp), (int) dp(sizeDp));
        }

        @Override
        protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float s = getWidth();
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(color);
            switch (kind) {
                case "lock":
                    LockGlyph.draw(c, cx, cy, s * 0.8f, color);
                    break;
                case "moon": {
                    Path a = new Path();
                    a.addCircle(cx, cy, s * 0.36f, Path.Direction.CW);
                    Path b = new Path();
                    b.addCircle(cx + s * 0.16f, cy - s * 0.10f, s * 0.31f, Path.Direction.CW);
                    a.op(b, Path.Op.DIFFERENCE);
                    c.drawPath(a, p);
                    break;
                }
                case "monitor": {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(2));
                    p.setStrokeCap(Paint.Cap.ROUND);
                    RectF r = new RectF(cx - s * 0.36f, cy - s * 0.30f, cx + s * 0.36f, cy + s * 0.14f);
                    c.drawRoundRect(r, dp(3), dp(3), p);
                    c.drawLine(cx, cy + s * 0.14f, cx, cy + s * 0.30f, p);
                    c.drawLine(cx - s * 0.16f, cy + s * 0.32f, cx + s * 0.16f, cy + s * 0.32f, p);
                    break;
                }
                case "band": {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(2));
                    RectF fr = new RectF(cx - s * 0.28f, cy - s * 0.36f, cx + s * 0.28f, cy + s * 0.36f);
                    c.drawRoundRect(fr, dp(4), dp(4), p);
                    p.setStyle(Paint.Style.FILL);
                    c.drawRect(fr.left + dp(2.5f), cy + s * 0.13f, fr.right - dp(2.5f), fr.bottom - dp(2.5f), p);
                    break;
                }
                default: {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(dp(2.5f));
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setStrokeJoin(Paint.Join.ROUND);
                    Path ch = new Path();
                    ch.moveTo(cx + s * 0.12f, cy - s * 0.25f);
                    ch.lineTo(cx - s * 0.12f, cy);
                    ch.lineTo(cx + s * 0.12f, cy + s * 0.25f);
                    c.drawPath(ch, p);
                    break;
                }
            }
        }
    }

    /** Hero illustration: video playing, shield blocking the touch. */
    public static class Hero extends Looper {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        public Hero(Context c) {
            super(c, 3200);
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), (int) dp(190));
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth();
            float cx = w / 2f;
            float pw = dp(236);
            float phh = dp(124);
            float left = cx - pw / 2f;
            float top = dp(34);
            double pulse = Math.sin(t * Math.PI * 2);

            // glow
            p.setShader(new RadialGradient(cx, top + phh / 2f, dp(150), 0x442F6BFF, 0x002F6BFF, Shader.TileMode.CLAMP));
            c.drawCircle(cx, top + phh / 2f, dp(150), p);
            p.setShader(null);

            // phone body
            r.set(left, top, left + pw, top + phh);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF0E1626);
            c.drawRoundRect(r, dp(18), dp(18), p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2.5f));
            p.setColor(0xFFBFCAE0);
            c.drawRoundRect(r, dp(18), dp(18), p);

            // screen (clipped)
            RectF sc = new RectF(left + dp(9), top + dp(9), left + pw - dp(9), top + phh - dp(9));
            c.save();
            Path clip = new Path();
            clip.addRoundRect(sc, dp(10), dp(10), Path.Direction.CW);
            c.clipPath(clip);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, sc.top, 0, sc.bottom, 0xFF5FB2F0, 0xFFD3EEFF, Shader.TileMode.CLAMP));
            c.drawRect(sc, p);
            p.setShader(null);
            // sun
            p.setColor(0xFFFFE27A);
            c.drawCircle(sc.right - dp(26), sc.top + dp(20), dp(8), p);
            // castle
            float kx = sc.right - dp(62);
            float ky = sc.bottom - dp(34);
            p.setColor(0xFFB9ABD9);
            c.drawRect(kx, ky - dp(22), kx + dp(26), ky + dp(10), p);
            c.drawRect(kx - dp(6), ky - dp(10), kx + dp(2), ky + dp(10), p);
            c.drawRect(kx + dp(24), ky - dp(10), kx + dp(32), ky + dp(10), p);
            p.setColor(0xFFD96BA0);
            Path roof = new Path();
            roof.moveTo(kx - dp(2), ky - dp(22));
            roof.lineTo(kx + dp(13), ky - dp(38));
            roof.lineTo(kx + dp(28), ky - dp(22));
            roof.close();
            c.drawPath(roof, p);
            // hills
            p.setColor(0xFF6DBE5B);
            r.set(sc.left - dp(30), sc.bottom - dp(34), sc.left + dp(120), sc.bottom + dp(40));
            c.drawOval(r, p);
            p.setColor(0xFF4FA346);
            r.set(sc.left + dp(60), sc.bottom - dp(28), sc.right + dp(40), sc.bottom + dp(40));
            c.drawOval(r, p);
            // boy
            float bx = sc.left + dp(40);
            float by = sc.top + dp(46);
            p.setColor(0xFFE0B040);
            r.set(bx - dp(20), by + dp(18), bx + dp(20), by + dp(60));
            c.drawOval(r, p);
            p.setColor(0xFF5B3A24);
            c.drawCircle(bx, by - dp(2), dp(21), p);
            p.setColor(0xFFF2B98D);
            c.drawCircle(bx, by + dp(4), dp(18), p);
            p.setColor(0xFF2B1B10);
            c.drawCircle(bx - dp(6), by + dp(2), dp(2), p);
            c.drawCircle(bx + dp(6), by + dp(2), dp(2), p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.8f));
            p.setStrokeCap(Paint.Cap.ROUND);
            r.set(bx - dp(7), by + dp(4), bx + dp(7), by + dp(14));
            c.drawArc(r, 20, 140, false, p);
            // play bar
            float by2 = sc.bottom - dp(11);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.WHITE);
            Path tri = new Path();
            tri.moveTo(sc.left + dp(8), by2 - dp(5));
            tri.lineTo(sc.left + dp(8), by2 + dp(5));
            tri.lineTo(sc.left + dp(16), by2);
            tri.close();
            c.drawPath(tri, p);
            float x1 = sc.left + dp(24);
            float x2 = sc.right - dp(26);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setColor(0x88FFFFFF);
            c.drawLine(x1, by2, x2, by2, p);
            p.setColor(Color.WHITE);
            float kxp = x1 + (x2 - x1) * (0.2f + 0.6f * t);
            c.drawLine(x1, by2, kxp, by2, p);
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(kxp, by2, dp(3.5f), p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.6f));
            r.set(sc.right - dp(20), by2 - dp(5), sc.right - dp(10), by2 + dp(5));
            c.drawRect(r, p);
            c.restore();

            // shield
            float scale = 1f + 0.04f * (float) pulse;
            float scx = cx + dp(26);
            float scy = top + phh / 2f - dp(2);
            c.save();
            c.scale(scale, scale, scx, scy);
            shield(c, scx, scy, dp(64), dp(78), 0x88DCE8FF, 0xCCFFFFFF, dp(3));
            // hand
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFF1F5FF);
            r.set(scx - dp(4), scy - dp(22), scx + dp(4), scy + dp(2));
            c.drawRoundRect(r, dp(4), dp(4), p);
            r.set(scx - dp(13), scy - dp(4), scx + dp(13), scy + dp(18));
            c.drawRoundRect(r, dp(7), dp(7), p);
            // red slash
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(5));
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(0xFFEF4444);
            c.drawLine(scx - dp(20), scy - dp(22), scx + dp(20), scy + dp(22), p);
            c.restore();

            // blocked tap ripple
            float rp = (t * 2f) % 1f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setColor(Color.argb((int) (200 * (1 - rp)), 255, 255, 255));
            c.drawCircle(scx - dp(50), scy + dp(8), dp(4) + rp * dp(16), p);

            // side rays
            float ra = 0.45f + 0.55f * (float) Math.abs(pulse);
            p.setStrokeWidth(dp(4));
            p.setColor(Color.argb((int) (255 * ra), 59, 130, 246));
            float lx = left - dp(14);
            float rx = left + pw + dp(14);
            float my = top + phh / 2f;
            c.drawLine(lx, my, lx - dp(14), my, p);
            c.drawLine(lx - dp(2), my - dp(14), lx - dp(14), my - dp(24), p);
            c.drawLine(lx - dp(2), my + dp(14), lx - dp(14), my + dp(24), p);
            c.drawLine(rx, my, rx + dp(14), my, p);
            c.drawLine(rx + dp(2), my - dp(14), rx + dp(14), my - dp(24), p);
            c.drawLine(rx + dp(2), my + dp(14), rx + dp(14), my + dp(24), p);
        }
    }
}
