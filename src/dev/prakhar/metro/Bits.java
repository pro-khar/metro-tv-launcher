package dev.prakhar.metro;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Small drawn pieces: the focus ring and the busy dots. */
final class Bits {
    /** A 3-unit white frame, 6 units outside the tile, that glides between tiles. */
    static final class Ring extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF now = new RectF(), from = new RectF(), to = new RectF();
        private ValueAnimator a;

        Ring(Context c) { super(c); p.setStyle(Paint.Style.STROKE); p.setColor(0xffffffff); setAlpha(0); }

        void to(RectF r, boolean glide) {
            to.set(r); to.inset(-M.u(6), -M.u(6));
            if (a != null) a.cancel();
            if (!glide || now.isEmpty() || M.still()) { now.set(to); invalidate(); return; }
            from.set(now);
            a = ValueAnimator.ofFloat(0, 1).setDuration(M.ms(320));
            a.setInterpolator(M.EASE);
            a.addUpdateListener(v -> {
                float t = (float) v.getAnimatedValue();
                now.set(from.left + (to.left - from.left) * t, from.top + (to.top - from.top) * t,
                    from.right + (to.right - from.right) * t, from.bottom + (to.bottom - from.bottom) * t);
                invalidate();
            });
            a.start();
        }

        @Override protected void onDraw(Canvas c) { p.setStrokeWidth(M.u(3)); c.drawRect(now, p); }
    }

    /** Five dots that run across while an app is opening. */
    static final class Dots extends View {
        private final Paint p = new Paint();
        private ValueAnimator a;
        private float t;

        Dots(Context c) { super(c); setVisibility(GONE); }

        void run(boolean on) {
            if (a != null) { a.cancel(); a = null; }
            setVisibility(on ? VISIBLE : GONE);
            if (!on || M.still()) return;
            a = ValueAnimator.ofFloat(0, 2.1f).setDuration(M.ms(2100));
            a.setInterpolator(null);
            a.setRepeatCount(ValueAnimator.INFINITE);
            a.addUpdateListener(v -> { t = (float) v.getAnimatedValue(); invalidate(); });
            a.start();
        }

        @Override protected void onDraw(Canvas c) {
            p.setColor(0xffffffff);
            float s = M.u(5), w = getWidth();
            for (int i = 0; i < 5; i++) {
                float k = (t - i * .12f) / 1.6f;
                if (k <= 0 || k >= 1) continue;
                float x = k < .35f ? .425f * M.EASE.getInterpolation(k / .35f)
                    : k < .65f ? .425f + .15f * (k - .35f) / .3f : .575f + .425f * M.EASE_OUT.getInterpolation((k - .65f) / .35f);
                p.setAlpha((int) (255 * Math.min(1, Math.min(k, 1 - k) * 8)));
                c.drawRect(x * w, 0, x * w + s, s, p);
            }
        }
    }

    /** Lumia-style round buttons on the corners of the tile being changed. */
    static final class Corners extends View {
        static final int MOVE = 0, HIDE = 1, INFO = 2, SIZE = 3; // top left, top right, bottom left, bottom right
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF now = new RectF(), from = new RectF(), to = new RectF();
        private ValueAnimator pop, glide;
        private float t;
        int at;
        boolean carrying, shrinks;

        Corners(Context c) { super(c); setVisibility(GONE); }

        void show(RectF r) {
            at = MOVE; carrying = false; now.set(r); to.set(r);
            setVisibility(VISIBLE);
            run(1, 420);
        }

        void hide() { if (getVisibility() == VISIBLE) run(0, 160); }

        private void run(float end, long d) {
            if (pop != null) pop.cancel();
            if (M.still()) { t = end; if (end == 0) setVisibility(GONE); invalidate(); return; }
            pop = ValueAnimator.ofFloat(end == 0 ? t : 0, end).setDuration(M.ms(d));
            pop.setInterpolator(null);
            pop.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); if (end == 0 && t == 0) setVisibility(GONE); invalidate(); });
            pop.start();
        }

        /** Follows the tile to its new place or size. */
        void follow(RectF r) {
            if (glide != null) glide.cancel();
            from.set(now); to.set(r);
            if (M.still()) { now.set(to); invalidate(); return; }
            glide = ValueAnimator.ofFloat(0, 1).setDuration(M.ms(350));
            glide.setInterpolator(M.EASE);
            glide.addUpdateListener(v -> {
                float k = (float) v.getAnimatedValue();
                now.set(from.left + (to.left - from.left) * k, from.top + (to.top - from.top) * k,
                    from.right + (to.right - from.right) * k, from.bottom + (to.bottom - from.bottom) * k);
                invalidate();
            });
            glide.start();
        }

        @Override protected void onDraw(Canvas c) {
            if (carrying) { arrows(c); return; }
            for (int i = 0; i < 4; i++) {
                float k = M.EASE.getInterpolation(Math.max(0, Math.min(1, t * 1.6f - i * .2f)));
                if (k <= 0) continue;
                c.save();
                c.translate(i % 2 == 0 ? now.left : now.right, i < 2 ? now.top : now.bottom);
                float s = M.u(1) * k * (i == at ? 1.12f : 1);
                c.scale(s, s);
                boolean on = i == at;
                p.setStyle(Paint.Style.FILL); p.setColor(on ? 0xffffffff : 0xff000000); c.drawCircle(0, 0, 22, p);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3); p.setColor(0xffffffff); c.drawCircle(0, 0, 21, p);
                p.setColor(on ? 0xff000000 : 0xffffffff); p.setStrokeWidth(2.6f);
                glyph(c, i);
                c.restore();
            }
        }

        private void glyph(Canvas c, int i) {
            if (i == MOVE) for (int q = 0; q < 4; q++) { c.drawLine(0, 0, 0, -11, p); c.drawLine(0, -12, -4, -8, p); c.drawLine(0, -12, 4, -8, p); c.rotate(90); }
            else if (i == INFO) { c.drawLine(0, -2, 0, 10, p); c.drawLine(0, -9.5f, 0, -6.5f, p); }
            else if (i == SIZE) { c.rotate(shrinks ? 225 : 45); c.drawLine(-10, 0, 9, 0, p); c.drawLine(10, 0, 3, -7, p); c.drawLine(10, 0, 3, 7, p); }
            else { // unpin: a pin with a stroke through it
                c.save(); c.rotate(45);
                c.drawRect(-4, -11, 4, 0, p); c.drawLine(-8, 0, 8, 0, p); c.drawLine(0, 0, 0, 11, p);
                c.restore();
                int ink = p.getColor();
                p.setColor(ink == 0xff000000 ? 0xffffffff : 0xff000000); p.setStrokeWidth(6); c.drawLine(-10, -10, 10, 10, p);
                p.setColor(ink); p.setStrokeWidth(2.6f); c.drawLine(-11, -11, 11, 11, p);
            }
        }

        /** Four arrows around the tile while it is being carried. */
        private void arrows(Canvas c) {
            p.setStyle(Paint.Style.STROKE); p.setColor(0xffffffff);
            for (int q = 0; q < 4; q++) {
                c.save();
                c.translate(q == 1 ? now.right : q == 3 ? now.left : now.centerX(), q == 0 ? now.top : q == 2 ? now.bottom : now.centerY());
                c.scale(M.u(1), M.u(1)); c.rotate(q * 90); p.setStrokeWidth(4);
                c.drawLine(-11, -12, 0, -23, p); c.drawLine(0, -23, 11, -12, p);
                c.restore();
            }
        }
    }
}
