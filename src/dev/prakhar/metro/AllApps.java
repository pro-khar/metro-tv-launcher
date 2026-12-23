package dev.prakhar.metro;

import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Every app, A to Z. OK opens one; right (or holding OK) reaches its round buttons. */
public final class AllApps extends Page {
    private static final int TOP = 138, ROW = 76, LETTER = 62;
    private static final int PIN = 0, INFO = 1, REMOVE = 2;

    private List<Tile> list = new ArrayList<>();
    private Set<String> pinned = new HashSet<>(), removable = new HashSet<>();
    private float[] tops = new float[0];
    private float height, scroll;
    private int at, button = -1, round;
    private ValueAnimator scroller;
    private ListView view;

    @Override String heading() { return "all apps"; }
    @Override View content() { return view = new ListView(); }

    @Override protected void onResume() { super.onResume(); load(); }
    @Override protected void onDestroy() { super.onDestroy(); round = -1; }

    /** Names first, then each app's colour and logo as they are worked out. */
    private void load() {
        final int mine = ++round;
        final List<Tile> had = list;
        new Thread(() -> {
            Set<String> pins = new HashSet<>(), can = new HashSet<>();
            List<Tile> l = apps.everything(pins, can);
            for (Tile t : l) for (Tile o : had) if (o.key.equals(t.key) && o.tiny != null) { t.tiny = o.tiny; t.color = o.color; }
            ui.post(() -> { if (mine == round) show(l, pins, can); });
            for (Tile t : l) {
                if (mine != round) return;
                if (t.tiny != null) continue;
                Tile made = new Tile(t.key, t.title); made.info = t.info;
                try { apps.dress(made); } catch (RuntimeException e) { continue; }
                ui.post(() -> { t.color = made.color; t.tiny = made.tiny; view.invalidate(); });
            }
        }, "all apps").start();
    }

    private void show(List<Tile> l, Set<String> pins, Set<String> can) {
        String keep = at < list.size() ? list.get(at).key : null;
        list = l; pinned = pins; removable = can;
        tops = new float[l.size()];
        float y = 0; String last = "";
        for (int i = 0; i < l.size(); i++) {
            String c = letter(l.get(i));
            if (!c.equals(last)) { y += LETTER; last = c; }
            tops[i] = y; y += ROW;
        }
        height = y;
        at = Math.max(0, Math.min(at, l.size() - 1)); // after an uninstall, stay at the same spot
        for (int i = 0; i < l.size(); i++) if (l.get(i).key.equals(keep)) at = i;
        choose(-1);
        reveal(false);
    }

    private static String letter(Tile t) {
        String s = t.title.isEmpty() ? "#" : t.title.substring(0, 1).toLowerCase(java.util.Locale.getDefault());
        return Character.isLetter(s.charAt(0)) ? s : "#";
    }

    private int buttons() { return list.isEmpty() ? 0 : removable.contains(list.get(at).key) ? 3 : 2; }
    private String says(int b) { return b == PIN ? pinned.contains(list.get(at).key) ? "unpin" : "pin to home" : b == INFO ? "app info" : b == REMOVE ? "uninstall" : heading(); }

    private void choose(int b) { button = b; title.setText(says(b)); view.invalidate(); if (!list.isEmpty()) view.setContentDescription(list.get(at).title); }

    @Override void key(int k) {
        if (list.isEmpty()) return;
        if (k == KeyEvent.KEYCODE_DPAD_UP && at > 0) { at--; choose(-1); reveal(true); }
        else if (k == KeyEvent.KEYCODE_DPAD_DOWN && at < list.size() - 1) { at++; choose(-1); reveal(true); }
        else if (k == KeyEvent.KEYCODE_DPAD_RIGHT && button < buttons() - 1) choose(button + 1);
        else if (k == KeyEvent.KEYCODE_DPAD_LEFT && button >= 0) choose(button - 1);
    }

    @Override void hold() { if (!list.isEmpty()) choose(PIN); }

    @Override void ok() {
        if (list.isEmpty()) return;
        Tile t = list.get(at);
        Uri u = Uri.parse("package:" + t.key);
        if (button < 0) open(apps.intent(t));
        else if (button == PIN) {
            boolean on = !pinned.contains(t.key);
            apps.pin(t.key, on);
            if (on) pinned.add(t.key); else pinned.remove(t.key);
            choose(PIN);
        } else if (button == INFO) open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, u));
        else try { startActivity(new Intent(Intent.ACTION_DELETE, u)); } catch (RuntimeException e) { open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, u)); } // Android asks first
    }

    /** Keeps the chosen row in the middle of the screen where it can. */
    private void reveal(boolean glide) {
        if (list.isEmpty()) return;
        float room = 720 - TOP, to = Math.max(0, Math.min(tops[at] + ROW / 2f - room / 2, height + 24 - room));
        if (scroller != null) scroller.cancel();
        if (!glide || M.still()) { scroll = to; view.invalidate(); return; }
        scroller = ValueAnimator.ofFloat(scroll, to).setDuration(M.ms(320));
        scroller.setInterpolator(M.EASE);
        scroller.addUpdateListener(a -> { scroll = (float) a.getAnimatedValue(); view.invalidate(); });
        scroller.start();
    }

    private final class ListView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF r = new RectF();
        ListView() { super(AllApps.this); setFocusable(true); setDefaultFocusHighlightEnabled(false); }

        /** Drawn in design units: the canvas is scaled once. */
        @Override protected void onDraw(Canvas c) {
            c.save();
            c.scale(M.u(1), M.u(1));
            c.clipRect(0, TOP - 8, 1280, 720);
            c.translate(0, TOP - scroll);
            String last = "";
            for (int i = 0; i < list.size(); i++) {
                Tile t = list.get(i);
                String l = letter(t);
                float y = tops[i];
                boolean head = !l.equals(last); last = l;
                if (y + ROW < scroll - 8 || y - LETTER > scroll + 720 - TOP) continue;
                if (head) { p.setColor(accent); text(M.semilight, 38); c.drawText(l, 48, y - 14, p); }
                boolean on = i == at;
                if (on) {
                    p.setStyle(Paint.Style.FILL); p.setColor(0x1fffffff); c.drawRect(48, y, 1232, y + ROW - 8, p);
                    if (button < 0) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3); p.setColor(0xffffffff); c.drawRect(43, y - 5, 1237, y + ROW - 3, p); p.setStyle(Paint.Style.FILL); }
                }
                icon(c, t, 48, y, ROW - 8);
                p.setColor(on ? 0xffffffff : 0xccffffff); text(M.semilight, 28);
                boolean home = pinned.contains(t.key);
                c.drawText(android.text.TextUtils.ellipsize(t.title, new android.text.TextPaint(p), 760, android.text.TextUtils.TruncateAt.END).toString(), 134, y + (home ? 32 : 43), p);
                if (home) { p.setColor(M.SUBTLE); text(M.regular, 15); c.drawText("on home screen", 134, y + 54, p); }
                if (on) for (int b = 0; b < buttons(); b++) button(c, b, 1200 - (buttons() - 1 - b) * 58, y + (ROW - 8) / 2f, home);
            }
            c.restore();
        }

        private void text(android.graphics.Typeface f, float size) { p.setTypeface(f); p.setTextSize(size); }

        private void icon(Canvas c, Tile t, float x, float y, float s) {
            p.setColor(t.color != 0 ? t.color : M.CHROME); c.drawRect(x, y, x + s, y + s, p);
            Tile.Face f = t.tiny;
            if (f == null) return;
            p.setColor(0xffffffff);
            if (f.glyph != null) { int d = Math.round(s * .22f); f.glyph.setBounds((int) x + d, (int) y + d, (int) (x + s) - d, (int) (y + s) - d); f.glyph.draw(c); return; }
            android.graphics.Bitmap b = f.mark != null ? f.mark : f.icon;
            if (b == null) return;
            float k = Math.min(s * .68f / b.getWidth(), s * .6f / b.getHeight()), w = b.getWidth() * k / 2, h = b.getHeight() * k / 2;
            r.set(x + s / 2 - w, y + s / 2 - h, x + s / 2 + w, y + s / 2 + h);
            c.drawBitmap(b, null, r, p);
        }

        private void button(Canvas c, int b, float x, float y, boolean home) {
            boolean on = b == button;
            c.save(); c.translate(x, y); if (on) c.scale(1.12f, 1.12f);
            p.setStyle(Paint.Style.FILL); p.setColor(on ? 0xffffffff : 0xff000000); c.drawCircle(0, 0, 22, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3); p.setColor(0xffffffff); c.drawCircle(0, 0, 21, p);
            p.setColor(on ? 0xff000000 : 0xffffffff); p.setStrokeWidth(2.6f);
            if (b == INFO) { c.drawLine(0, -2, 0, 10, p); c.drawLine(0, -9.5f, 0, -6.5f, p); }
            else if (b == REMOVE) { // a bin
                c.drawLine(-9, -7, 9, -7, p); c.drawLine(-3, -10.5f, 3, -10.5f, p);
                c.drawLine(-7, -7, -5.5f, 10, p); c.drawLine(7, -7, 5.5f, 10, p); c.drawLine(-6, 10, 6, 10, p); c.drawLine(0, -3, 0, 6, p);
            } else {
                c.save(); c.rotate(45); c.drawRect(-4, -11, 4, 0, p); c.drawLine(-8, 0, 8, 0, p); c.drawLine(0, 0, 0, 11, p); c.restore();
                if (home) { int ink = p.getColor(); p.setColor(on ? 0xffffffff : 0xff000000); p.setStrokeWidth(6); c.drawLine(-10, -10, 10, 10, p); p.setColor(ink); p.setStrokeWidth(2.6f); c.drawLine(-11, -11, 11, 11, p); }
            }
            p.setStyle(Paint.Style.FILL);
            c.restore();
        }
    }
}
