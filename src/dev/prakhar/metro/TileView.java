package dev.prakhar.metro;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

/** Draws a tile's current face, and turns or slides to the next one. */
final class TileView extends View {
    final Tile tile;
    private final Home home;
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Rect src = new Rect();
    private final RectF dst = new RectF();
    private int face, prev = -1;
    private float slide = 1f, counted = 1f;
    private ValueAnimator counter, slider;

    TileView(Context c, Home h, Tile t) {
        super(c);
        home = h; tile = t;
        setFocusable(true);
        setDefaultFocusHighlightEnabled(false); // the ring shows focus; keep the accent true
        setContentDescription(t.title);
        M.perspective(this, 1100);
    }

    void next() {
        if (tile.faces.size() < 2 || tile.size == M.SMALL || M.still()) return;
        final int n = (face + 1) % tile.faces.size();
        if (tile.slide) {
            if (slider != null) slider.cancel();
            prev = face; face = n;
            slider = ValueAnimator.ofFloat(0, 1).setDuration(M.ms(750));
            slider.setInterpolator(M.EASE);
            slider.addUpdateListener(a -> { slide = (float) a.getAnimatedValue(); invalidate(); });
            slider.start();
            return;
        }
        setPivotX(getWidth() / 2f); setPivotY(getHeight() / 2f);
        animate().cancel();
        animate().rotationX(90).setStartDelay(0).setDuration(M.ms(150)).setInterpolator(M.EASE_IN).withLayer().withEndAction(() -> {
            face = n; invalidate();
            setRotationX(-90);
            animate().rotationX(0).setStartDelay(0).setDuration(M.ms(320)).setInterpolator(M.EASE).withLayer().start();
        }).start();
    }

    /** Numbers run up from zero as the page arrives. */
    void countUp(long delay) {
        boolean has = false;
        for (Tile.Face f : tile.faces) has |= f.count >= 0;
        if (!has || M.still()) return;
        if (counter != null) counter.cancel();
        counted = 0;
        counter = ValueAnimator.ofFloat(0, 1).setDuration(M.ms(900));
        counter.setStartDelay(M.ms(delay));
        counter.setInterpolator(M.EASE);
        counter.addUpdateListener(a -> { counted = (float) a.getAnimatedValue(); invalidate(); });
        counter.start();
    }

    /** The picture on the tile right now, if it is showing one. */
    android.graphics.Bitmap art() { return face < tile.faces.size() ? tile.faces.get(face).art : null; }

    void stop() {
        if (counter != null) counter.cancel();
        if (slider != null) slider.cancel();
        counted = 1; slide = 1; prev = -1;
        animate().cancel();
        setRotationX(0);
    }

    /** Lets a fading tile draw straight to the screen instead of through a buffer. */
    @Override public boolean hasOverlappingRendering() { return false; }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (tile.faces.isEmpty()) { c.drawColor(color()); return; }
        if (tile.size == M.SMALL && tile.tiny != null) { draw(c, tile.tiny, w, h); return; }
        if (face >= tile.faces.size()) face = 0;
        if (slide < 1 && prev >= 0 && prev < tile.faces.size()) {
            c.save(); c.clipRect(0, 0, w, h);
            c.translate(0, -h * slide); draw(c, tile.faces.get(prev), w, h);
            c.translate(0, h); draw(c, tile.faces.get(face), w, h);
            c.restore();
        } else draw(c, tile.faces.get(face), w, h);
    }

    private int color() { return tile.color != 0 ? tile.color : home.accent(); }

    private android.graphics.LinearGradient shade;
    private int shadeH;

    /** A show: its picture edge to edge, the title at the foot, the app's symbol in the corner. */
    private void show(Canvas c, Tile.Face f, int w, int h) {
        bmp.setColor(0xffffffff);
        int bw = f.art.getWidth(), bh = f.art.getHeight(), cw = Math.min(bw, bh * w / h), ch = Math.min(bh, bw * h / w);
        src.set((bw - cw) / 2, tile.tall ? (bh - ch) * 2 / 5 : bh - ch, (bw + cw) / 2, tile.tall ? (bh - ch) * 2 / 5 + ch : bh); // trim from the top, where the apps print their badges
        dst.set(0, 0, w, h);
        c.drawBitmap(f.art, src, dst, bmp);
        if (shade == null || shadeH != h) {
            shadeH = h;
            shade = new android.graphics.LinearGradient(0, 0, 0, h, new int[]{0x73000000, 0x00000000, 0x00000000, 0xe6000000, 0xf5000000}, new float[]{0, .34f, .4f, .74f, 1}, android.graphics.Shader.TileMode.CLAMP);
        }
        bmp.setShader(shade); c.drawRect(dst, bmp); bmp.setShader(null);
        float x = M.u(tile.tall ? 24 : 12), foot = h - M.u(tile.tall ? 22 : 12), wide = tile.tall ? M.u(680) : w - 2 * x;
        if (f.progress > 0) {
            bmp.setColor(0x59ffffff); c.drawRect(0, h - M.u(4), w, h, bmp);
            bmp.setColor(home.accent()); c.drawRect(0, h - M.u(4), w * f.progress, h, bmp);
            bmp.setColor(0xffffffff);
        }
        if (f.small != null && tile.tall) {
            text(M.regular, 18); text.setColor(0xd9ffffff);
            android.text.StaticLayout d = android.text.StaticLayout.Builder.obtain(f.small, 0, f.small.length(), text, (int) wide).setIncludePad(false)
                .setMaxLines(3).setEllipsize(TextUtils.TruncateAt.END).build();
            c.save(); c.translate(x, foot - d.getHeight()); d.draw(c); c.restore();
            foot -= d.getHeight() + M.u(6);
        } else if (f.small != null) { text(M.regular, 12.5f); text.setColor(0xd9ffffff); line(c, f.small, x, foot - M.u(3), w); foot -= M.u(18); }
        text(tile.tall ? M.semilight : M.regular, tile.tall ? 48 : tile.size == M.WIDE ? 18 : 15);
        android.text.StaticLayout l = android.text.StaticLayout.Builder.obtain(f.name, 0, f.name.length(), text, (int) wide).setIncludePad(false)
            .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).build();
        c.save(); c.translate(x, foot - l.getHeight()); l.draw(c); c.restore();
        Tile.Face logo = tile.tiny;
        float s = M.u(tile.tall ? 44 : 30);
        if (logo != null && logo.glyph != null) { logo.glyph.setBounds((int) x, (int) x, (int) (x + s), (int) (x + s)); logo.glyph.draw(c); }
        else if (logo != null && logo.mark != null) {
            float k = s / logo.mark.getHeight();
            dst.set(x, x, x + logo.mark.getWidth() * k, x + s);
            c.drawBitmap(logo.mark, null, dst, bmp);
        }
    }

    private void draw(Canvas c, Tile.Face f, int w, int h) {
        if (f.art != null) { show(c, f, w, h); return; }
        boolean small = tile.size == M.SMALL;
        dst.set(0, 0, w, h);
        bmp.setColor(color());
        c.drawRect(dst, bmp);
        bmp.setColor(0xffffffff);
        boolean titled = !small && tile.title != null && !f.word && f.name == null;
        float lift = titled ? M.u(9) : 0;
        if (f.mark != null) {
            float bw = f.mark.getWidth(), bh = f.mark.getHeight();
            float maxW = w * (small ? .64f : tile.size == M.WIDE ? .6f : f.word ? .76f : .46f), maxH = h * (small ? .56f : f.word ? .5f : .42f);
            float s = Math.min(maxW / bw, maxH / bh);
            dst.set((w - bw * s) / 2, (h - bh * s) / 2 - lift, (w + bw * s) / 2, (h + bh * s) / 2 - lift);
            c.drawBitmap(f.mark, null, dst, bmp);
        }
        if (f.name != null) {
            text(M.semilight, small ? 20 : 38);
            int in = M.px(small ? 9 : 14);
            c.save(); c.translate(in, in);
            android.text.StaticLayout.Builder.obtain(f.name, 0, f.name.length(), text, w - 2 * in).setIncludePad(false).setLineSpacing(0, .92f)
                .setMaxLines(4).setEllipsize(TextUtils.TruncateAt.END).build().draw(c);
            c.restore();
        }
        if (f.icon != null) {
            float s = small ? w * .62f : M.u(96);
            dst.set((w - s) / 2, (h - s) / 2 - lift, (w + s) / 2, (h + s) / 2 - lift);
            c.drawBitmap(f.icon, null, dst, bmp);
        }
        if (f.glyph != null) {
            int s = (int) (small ? w * .56f : M.u(84));
            f.glyph.setBounds((w - s) / 2, (int) ((h - s) / 2 - lift), (w + s) / 2, (int) ((h + s) / 2 - lift));
            f.glyph.draw(c);
        }
        float x = M.u(12);
        String big = f.count >= 0 ? String.valueOf(Math.round(f.count * counted)) : f.text;
        if (big != null) {
            text(M.light, 64); text.setLetterSpacing(-.02f);
            c.drawText(big, x, M.u(62), text);
            text.setLetterSpacing(0);
            if (f.small != null) { text(M.regular, 18); line(c, f.small, x, M.u(90), w); }
        }
        if (titled) {
            text(M.regular, 15);
            text.setShadowLayer(M.u(6), 0, 0, 0x59000000);
            line(c, tile.title, x, h - M.u(14), w);
            text.clearShadowLayer();
        }
    }

    private void text(android.graphics.Typeface f, float size) { text.setTypeface(f); text.setTextSize(M.u(size)); text.setColor(0xffffffff); }

    private void line(Canvas c, String s, float x, float y, int w) {
        CharSequence cut = TextUtils.ellipsize(s, text, w - 2 * x, TextUtils.TruncateAt.END);
        c.drawText(cut, 0, cut.length(), x, y, text);
    }
}
